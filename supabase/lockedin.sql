-- LockedIn friends and leagues.
-- All data lives in the private "lockedin" schema. The app cannot read the tables.
-- It can only call the public li_* functions, and each one checks the device secret.
-- Lives in the social-gecko Supabase project (ref hxoxivbfxzrkszwevjin).
-- Safe to run in a shared project: nothing outside "lockedin" and li_* is touched.

create extension if not exists pgcrypto with schema extensions;
create schema if not exists lockedin;
revoke all on schema lockedin from public, anon, authenticated;

create table if not exists lockedin.users (
  id          uuid primary key default gen_random_uuid(),
  secret_hash text not null unique,
  name        text not null default 'Learner' check (char_length(name) between 1 and 24),
  emoji       text not null default '🙂' check (char_length(emoji) <= 8),
  code        text not null unique,
  tier        int  not null default 0 check (tier between 0 and 5),
  streak      int  not null default 0,
  level       int  not null default 1,
  total_xp    bigint not null default 0,
  today       date,
  today_xp    int  not null default 0,
  lesson_today boolean not null default false,
  created_at  timestamptz not null default now(),
  last_seen   timestamptz not null default now()
);

create table if not exists lockedin.week_xp (
  user_id uuid not null references lockedin.users(id) on delete cascade,
  week    date not null,
  xp      int  not null default 0,
  primary key (user_id, week)
);

create table if not exists lockedin.friends (
  a uuid not null references lockedin.users(id) on delete cascade,
  b uuid not null references lockedin.users(id) on delete cascade,
  created_at timestamptz not null default now(),
  primary key (a, b),
  check (a <> b)
);
create index if not exists friends_b on lockedin.friends (b);

create table if not exists lockedin.leagues (
  id   bigint generated always as identity primary key,
  week date not null,
  tier int  not null
);
create index if not exists leagues_week_tier on lockedin.leagues (week, tier);

create table if not exists lockedin.league_members (
  user_id   uuid not null references lockedin.users(id) on delete cascade,
  week      date not null,
  league_id bigint not null references lockedin.leagues(id) on delete cascade,
  primary key (user_id, week)
);
create index if not exists league_members_league on lockedin.league_members (league_id);

create table if not exists lockedin.cheers (
  id      bigint generated always as identity primary key,
  from_id uuid not null references lockedin.users(id) on delete cascade,
  to_id   uuid not null references lockedin.users(id) on delete cascade,
  emoji   text not null check (char_length(emoji) <= 8),
  created_at timestamptz not null default now(),
  seen    boolean not null default false
);
create index if not exists cheers_to on lockedin.cheers (to_id, seen);
create index if not exists cheers_from on lockedin.cheers (from_id, to_id, created_at);

alter table lockedin.users enable row level security;
alter table lockedin.week_xp enable row level security;
alter table lockedin.friends enable row level security;
alter table lockedin.leagues enable row level security;
alter table lockedin.league_members enable row level security;
alter table lockedin.cheers enable row level security;

-- ---------------------------------------------------------------- helpers (private)

create or replace function lockedin.week_now() returns date
language sql stable set search_path = '' as $$
  select date_trunc('week', now() at time zone 'utc')::date
$$;

create or replace function lockedin.me(p_secret text) returns uuid
language plpgsql volatile security definer set search_path = '' as $$
declare v uuid;
begin
  if p_secret is null or char_length(p_secret) < 32 then raise exception 'bad secret'; end if;
  select id into v from lockedin.users
   where secret_hash = encode(extensions.digest(p_secret, 'sha256'), 'hex');
  if v is null then raise exception 'not registered'; end if;
  update lockedin.users set last_seen = now() where id = v and last_seen < now() - interval '1 minute';
  return v;
end $$;

create or replace function lockedin.public_user(u lockedin.users, p_me uuid) returns jsonb
language sql stable set search_path = '' as $$
  select jsonb_build_object(
    'id', u.id, 'name', u.name, 'emoji', u.emoji, 'tier', u.tier,
    'streak', u.streak, 'level', u.level, 'total_xp', u.total_xp,
    'today_xp', case when u.today >= (now() at time zone 'utc')::date - 1 then u.today_xp else 0 end,
    'lesson_today', coalesce(u.lesson_today and u.today >= (now() at time zone 'utc')::date - 1, false),
    'week_xp', coalesce((select xp from lockedin.week_xp w where w.user_id = u.id and w.week = lockedin.week_now()), 0),
    'last_seen', u.last_seen, 'me', u.id = p_me)
$$;

-- Put the user in a league for this week. Top 5 of last week move up, bottom 5 move down.
create or replace function lockedin.join_league(p_me uuid) returns bigint
language plpgsql security definer set search_path = '' as $$
declare
  w date := lockedin.week_now();
  lid bigint; t int; prev_league bigint; prev_rank int; prev_size int; prev_xp int;
begin
  select league_id into lid from lockedin.league_members where user_id = p_me and week = w;
  if lid is not null then return lid; end if;

  select tier into t from lockedin.users where id = p_me;
  select league_id into prev_league from lockedin.league_members where user_id = p_me and week = w - 7;
  if prev_league is not null then
    with r as (
      select m.user_id, coalesce(x.xp, 0) as xp,
             rank() over (order by coalesce(x.xp, 0) desc) as rk, count(*) over () as n
        from lockedin.league_members m
        left join lockedin.week_xp x on x.user_id = m.user_id and x.week = w - 7
       where m.league_id = prev_league)
    select rk, n, xp into prev_rank, prev_size, prev_xp from r where user_id = p_me;
    if prev_xp > 0 and prev_rank <= 5 then t := least(t + 1, 5);
    elsif prev_size >= 10 and prev_rank > prev_size - 5 then t := greatest(t - 1, 0);
    end if;
    update lockedin.users set tier = t where id = p_me;
  end if;

  perform pg_advisory_xact_lock(hashtext('lockedin.league:' || w || ':' || t));
  select l.id into lid from lockedin.leagues l
   where l.week = w and l.tier = t
     and (select count(*) from lockedin.league_members m where m.league_id = l.id) < 20
   order by l.id limit 1;
  if lid is null then
    insert into lockedin.leagues (week, tier) values (w, t) returning id into lid;
  end if;
  insert into lockedin.league_members (user_id, week, league_id) values (p_me, w, lid)
  on conflict (user_id, week) do nothing;
  select league_id into lid from lockedin.league_members where user_id = p_me and week = w;
  return lid;
end $$;

-- ---------------------------------------------------------------- public API

create or replace function public.li_register(p_secret text, p_name text, p_emoji text) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare h text; u lockedin.users; c text; i int := 0;
begin
  if p_secret is null or char_length(p_secret) < 32 then raise exception 'bad secret'; end if;
  h := encode(extensions.digest(p_secret, 'sha256'), 'hex');
  select * into u from lockedin.users where secret_hash = h;
  if u.id is null then
    loop
      c := upper(substr(translate(encode(extensions.gen_random_bytes(8), 'base64'), '+/=0O1Il', ''), 1, 6));
      exit when char_length(c) = 6 and not exists (select 1 from lockedin.users where code = c);
      i := i + 1; if i > 20 then raise exception 'code'; end if;
    end loop;
    insert into lockedin.users (secret_hash, name, emoji, code)
    values (h, left(coalesce(nullif(trim(p_name), ''), 'Learner'), 24), left(coalesce(nullif(p_emoji, ''), '🙂'), 8), c)
    returning * into u;
  end if;
  return jsonb_build_object('id', u.id, 'code', u.code);
end $$;

create or replace function public.li_profile(p_secret text, p_name text, p_emoji text) returns void
language plpgsql security definer set search_path = '' as $$
declare v uuid := lockedin.me(p_secret);
begin
  update lockedin.users
     set name = left(coalesce(nullif(trim(p_name), ''), name), 24),
         emoji = left(coalesce(nullif(p_emoji, ''), emoji), 8)
   where id = v;
end $$;

-- Send this device's numbers. XP values are capped so one bad client cannot wreck a league.
create or replace function public.li_sync(p_secret text, p_week_xp int, p_streak int, p_level int,
                                          p_total_xp bigint, p_today_xp int, p_lesson_today boolean) returns void
language plpgsql security definer set search_path = '' as $$
declare v uuid := lockedin.me(p_secret);
begin
  update lockedin.users set
    streak = greatest(0, least(p_streak, 10000)),
    level = greatest(1, least(p_level, 1000)),
    total_xp = greatest(0, least(p_total_xp, 10000000)),
    today = (now() at time zone 'utc')::date,
    today_xp = greatest(0, least(p_today_xp, 5000)),
    lesson_today = coalesce(p_lesson_today, false)
  where id = v;
  insert into lockedin.week_xp (user_id, week, xp)
  values (v, lockedin.week_now(), greatest(0, least(p_week_xp, 20000)))
  on conflict (user_id, week) do update set xp = excluded.xp;
  perform lockedin.join_league(v);
end $$;

create or replace function public.li_add_friend(p_secret text, p_code text) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare v uuid := lockedin.me(p_secret); f lockedin.users;
begin
  select * into f from lockedin.users where code = upper(trim(p_code));
  if f.id is null then raise exception 'No one has that code'; end if;
  if f.id = v then raise exception 'That is your own code'; end if;
  if (select count(*) from lockedin.friends where a = v) >= 100 then raise exception 'You have 100 friends already'; end if;
  insert into lockedin.friends (a, b) values (v, f.id), (f.id, v) on conflict do nothing;
  return lockedin.public_user(f, v);
end $$;

create or replace function public.li_remove_friend(p_secret text, p_id uuid) returns void
language plpgsql security definer set search_path = '' as $$
declare v uuid := lockedin.me(p_secret);
begin
  delete from lockedin.friends where (a = v and b = p_id) or (a = p_id and b = v);
end $$;

create or replace function public.li_friends(p_secret text) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare v uuid := lockedin.me(p_secret);
begin
  return coalesce((
    select jsonb_agg(lockedin.public_user(u, v) order by
             coalesce((select xp from lockedin.week_xp w where w.user_id = u.id and w.week = lockedin.week_now()), 0) desc)
      from lockedin.users u
     where u.id = v or u.id in (select b from lockedin.friends where a = v)), '[]'::jsonb);
end $$;

create or replace function public.li_league(p_secret text) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare v uuid := lockedin.me(p_secret); lid bigint; t int;
begin
  lid := lockedin.join_league(v);
  select tier into t from lockedin.leagues where id = lid;
  return jsonb_build_object(
    'tier', t,
    'week', lockedin.week_now(),
    'ends', (lockedin.week_now() + 7)::timestamp at time zone 'utc',
    'members', coalesce((
      select jsonb_agg(lockedin.public_user(u, v) order by coalesce(x.xp, 0) desc, u.created_at)
        from lockedin.league_members m
        join lockedin.users u on u.id = m.user_id
        left join lockedin.week_xp x on x.user_id = u.id and x.week = m.week
       where m.league_id = lid), '[]'::jsonb));
end $$;

create or replace function public.li_cheer(p_secret text, p_to uuid, p_emoji text) returns void
language plpgsql security definer set search_path = '' as $$
declare v uuid := lockedin.me(p_secret);
begin
  if not exists (select 1 from lockedin.friends where a = v and b = p_to) then raise exception 'Not your friend'; end if;
  if exists (select 1 from lockedin.cheers where from_id = v and to_id = p_to and created_at > now() - interval '10 minutes') then
    raise exception 'Wait a few minutes before you cheer again';
  end if;
  insert into lockedin.cheers (from_id, to_id, emoji) values (v, p_to, left(coalesce(nullif(p_emoji, ''), '👏'), 8));
end $$;

-- New cheers for me. They are marked as seen.
create or replace function public.li_inbox(p_secret text) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare v uuid := lockedin.me(p_secret); r jsonb;
begin
  select coalesce(jsonb_agg(jsonb_build_object('name', u.name, 'emoji', c.emoji, 'from_emoji', u.emoji, 'at', c.created_at)
                            order by c.created_at), '[]'::jsonb)
    into r
    from lockedin.cheers c join lockedin.users u on u.id = c.from_id
   where c.to_id = v and not c.seen;
  update lockedin.cheers set seen = true where to_id = v and not seen;
  delete from lockedin.cheers where created_at < now() - interval '30 days';
  return r;
end $$;

create or replace function public.li_delete(p_secret text) returns void
language plpgsql security definer set search_path = '' as $$
declare v uuid := lockedin.me(p_secret);
begin
  delete from lockedin.users where id = v;
end $$;

-- Only the li_* functions are callable from the app.
revoke all on all functions in schema lockedin from public, anon, authenticated;
revoke all on function public.li_register(text, text, text), public.li_profile(text, text, text),
  public.li_sync(text, int, int, int, bigint, int, boolean), public.li_add_friend(text, text),
  public.li_remove_friend(text, uuid), public.li_friends(text), public.li_league(text),
  public.li_cheer(text, uuid, text), public.li_inbox(text), public.li_delete(text) from public;
grant execute on function public.li_register(text, text, text), public.li_profile(text, text, text),
  public.li_sync(text, int, int, int, bigint, int, boolean), public.li_add_friend(text, text),
  public.li_remove_friend(text, uuid), public.li_friends(text), public.li_league(text),
  public.li_cheer(text, uuid, text), public.li_inbox(text), public.li_delete(text) to anon, authenticated;

-- Only the app (anon key) calls these. Signed-in users of the host project do not need them.
revoke execute on function public.li_register(text, text, text), public.li_profile(text, text, text),
  public.li_sync(text, int, int, int, bigint, int, boolean), public.li_add_friend(text, text),
  public.li_remove_friend(text, uuid), public.li_friends(text), public.li_league(text),
  public.li_cheer(text, uuid, text), public.li_inbox(text), public.li_delete(text) from authenticated;
