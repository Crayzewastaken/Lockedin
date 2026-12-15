-- LockedIn build 57: 7-day morning-lock challenges between two friends, crash reports, and "delete my backup".
-- Same rules as lockedin.sql: private tables, and the app only calls public li_* functions.

-- ---------------------------------------------------------------- challenges

create table if not exists lockedin.challenges (
  id         bigint generated always as identity primary key,
  a          uuid not null references lockedin.users(id) on delete cascade,  -- who asked
  b          uuid not null references lockedin.users(id) on delete cascade,
  start_day  date,                                                           -- null = not accepted yet
  created_at timestamptz not null default now(),
  check (a <> b)
);
create unique index if not exists challenges_pair on lockedin.challenges (least(a, b), greatest(a, b));
create index if not exists challenges_a on lockedin.challenges (a);
create index if not exists challenges_b on lockedin.challenges (b);

create table if not exists lockedin.challenge_days (
  challenge_id bigint not null references lockedin.challenges(id) on delete cascade,
  user_id      uuid not null references lockedin.users(id) on delete cascade,
  day          date not null,
  primary key (challenge_id, user_id, day)
);
create index if not exists challenge_days_user on lockedin.challenge_days (user_id);

alter table lockedin.challenges enable row level security;
alter table lockedin.challenge_days enable row level security;

-- Ask a friend. If the friend already asked you, this accepts. p_day = today on this phone.
create or replace function public.li_challenge_ask(p_secret text, p_to uuid, p_day date) returns void
language plpgsql security definer set search_path = '' as $$
declare v uuid := lockedin.me(p_secret); c lockedin.challenges;
begin
  if not exists (select 1 from lockedin.friends where a = v and b = p_to) then raise exception 'Not your friend'; end if;
  select * into c from lockedin.challenges where least(a, b) = least(v, p_to) and greatest(a, b) = greatest(v, p_to) for update;
  if c.id is not null then
    if c.start_day is null and c.a = v then raise exception 'You already asked. Wait for an answer.'; end if;
    if c.start_day is null then perform public.li_challenge_answer(p_secret, c.id, true, p_day); return; end if;
    if c.start_day + 7 > (now() at time zone 'utc')::date then raise exception 'You already have a challenge together'; end if;
    delete from lockedin.challenges where id = c.id;
  end if;
  if (select count(*) from lockedin.challenges where v in (a, b)) >= 20 then raise exception 'You have 20 challenges already'; end if;
  insert into lockedin.challenges (a, b) values (v, p_to) on conflict do nothing;
end $$;

-- Accept: it starts tomorrow. Refuse or stop: it is deleted for both.
create or replace function public.li_challenge_answer(p_secret text, p_id bigint, p_yes boolean, p_day date) returns void
language plpgsql security definer set search_path = '' as $$
declare v uuid := lockedin.me(p_secret); u date := (now() at time zone 'utc')::date;
begin
  if p_yes then
    update lockedin.challenges set start_day = least(greatest(coalesce(p_day, u), u - 1), u + 1) + 1
     where id = p_id and b = v and start_day is null;
  else
    delete from lockedin.challenges where id = p_id and v in (a, b);
  end if;
end $$;

-- The days with a finished morning lock. The phone sends its last days again each time, so nothing is lost offline.
create or replace function public.li_challenge_mark(p_secret text, p_days date[]) returns void
language plpgsql security definer set search_path = '' as $$
declare v uuid := lockedin.me(p_secret); u date := (now() at time zone 'utc')::date;
begin
  insert into lockedin.challenge_days (challenge_id, user_id, day)
  select c.id, v, d.day
    from lockedin.challenges c cross join (select distinct unnest(p_days[1:14]) as day) d
   where v in (c.a, c.b) and d.day between c.start_day and c.start_day + 6 and d.day between u - 10 and u + 1
  on conflict do nothing;
end $$;

create or replace function public.li_challenges(p_secret text) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare v uuid := lockedin.me(p_secret); r jsonb;
begin
  delete from lockedin.crashes where last_at < now() - interval '90 days';
  delete from lockedin.challenges where v in (a, b)
     and (start_day < (now() at time zone 'utc')::date - 14 or (start_day is null and created_at < now() - interval '14 days'));
  select coalesce(jsonb_agg(jsonb_build_object(
           'id', c.id, 'friend_id', f.id, 'name', f.name, 'emoji', f.emoji, 'mine', c.a = v, 'start', c.start_day,
           'me', (select coalesce(jsonb_agg(d.day order by d.day), '[]'::jsonb) from lockedin.challenge_days d where d.challenge_id = c.id and d.user_id = v),
           'them', (select coalesce(jsonb_agg(d.day order by d.day), '[]'::jsonb) from lockedin.challenge_days d where d.challenge_id = c.id and d.user_id = f.id)
         ) order by c.created_at desc), '[]'::jsonb)
    into r
    from lockedin.challenges c join lockedin.users f on f.id = case when c.a = v then c.b else c.a end
   where v in (c.a, c.b);
  return r;
end $$;

-- If two people stop being friends, their challenge goes too.
create or replace function public.li_remove_friend(p_secret text, p_id uuid) returns void
language plpgsql security definer set search_path = '' as $$
declare v uuid := lockedin.me(p_secret);
begin
  delete from lockedin.friends where (a = v and b = p_id) or (a = p_id and b = v);
  delete from lockedin.challenges where (a = v and b = p_id) or (a = p_id and b = v);
end $$;

-- ---------------------------------------------------------------- crash reports

-- No name, no id and no phone link. The same crash is one row with a count. Kept 90 days.
create table if not exists lockedin.crashes (
  id       bigint generated always as identity primary key,
  hash     text not null unique,
  build    int  not null,
  android  int  not null,
  device   text not null,
  trace    text not null,
  n        int  not null default 1,
  first_at timestamptz not null default now(),
  last_at  timestamptz not null default now()
);
alter table lockedin.crashes enable row level security;

create or replace function public.li_crash(p_build int, p_android int, p_device text, p_trace text) returns void
language plpgsql security definer set search_path = '' as $$
declare h text; t text := left(trim(coalesce(p_trace, '')), 8000);
begin
  if char_length(t) < 20 then raise exception 'Empty report'; end if;
  h := encode(extensions.digest(coalesce(p_build, 0) || t, 'sha256'), 'hex');
  delete from lockedin.crashes where last_at < now() - interval '90 days';
  update lockedin.crashes set n = n + 1, last_at = now() where hash = h;
  if found then return; end if;
  -- Anyone can call this, so it can never fill the database.
  if (select count(*) from lockedin.crashes) >= 1000
     or (select count(*) from lockedin.crashes where first_at > now() - interval '1 hour') >= 50 then return; end if;
  insert into lockedin.crashes (hash, build, android, device, trace)
  values (h, coalesce(p_build, 0), coalesce(p_android, 0), left(coalesce(p_device, '?'), 60), t)
  on conflict (hash) do update set n = lockedin.crashes.n + 1, last_at = now();
end $$;

-- ---------------------------------------------------------------- delete my data

-- Deletes the cloud backup of a key. It also works when the key has expired.
create or replace function public.li_backup_delete(p_key text) returns void
language sql security definer set search_path = '' as $$
  delete from lockedin.backups b using lockedin.licenses l
   where b.license_id = l.id and l.key_hash = lockedin.key_hash(p_key);
$$;

revoke all on function public.li_challenge_ask(text, uuid, date), public.li_challenge_answer(text, bigint, boolean, date),
  public.li_challenge_mark(text, date[]), public.li_challenges(text), public.li_remove_friend(text, uuid),
  public.li_crash(int, int, text, text), public.li_backup_delete(text) from public, anon, authenticated;
grant execute on function public.li_challenge_ask(text, uuid, date), public.li_challenge_answer(text, bigint, boolean, date),
  public.li_challenge_mark(text, date[]), public.li_challenges(text), public.li_remove_friend(text, uuid),
  public.li_crash(int, int, text, text), public.li_backup_delete(text) to anon;
