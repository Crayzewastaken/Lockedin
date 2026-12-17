-- LockedIn build 65: study rooms for groups, and a fixed time to study with a friend each week.
-- Same rules as lockedin.sql: private tables, and the app only calls public li_* functions.
-- The server never gets the subject.

-- ---------------------------------------------------------------- group rooms
create table if not exists lockedin.halls (
  id         bigint generated always as identity primary key,
  group_id   bigint not null references lockedin.groups(id) on delete cascade,
  owner      uuid   not null references lockedin.users(id) on delete cascade,
  sec        int    not null check (sec between 60 and 14400),
  silent     boolean not null default true,
  created_at timestamptz not null default now()
);
create index if not exists halls_group on lockedin.halls (group_id);
create index if not exists halls_owner on lockedin.halls (owner);
create index if not exists halls_created on lockedin.halls (created_at);
create table if not exists lockedin.hall_people (
  hall_id bigint not null references lockedin.halls(id) on delete cascade,
  user_id uuid   not null references lockedin.users(id) on delete cascade,
  state   text   not null default 'run' check (state in ('run', 'stop', 'done', 'left')),
  sec     int    not null default 0,
  at      timestamptz not null default now(),
  joined  timestamptz not null default now(),
  primary key (hall_id, user_id)
);
create index if not exists hall_people_user on lockedin.hall_people (user_id);
alter table lockedin.halls enable row level security;
alter table lockedin.hall_people enable row level security;

-- A room, as [p_me] sees it. The same form as lockedin.study_view, and "people" has the others.
create or replace function lockedin.hall_view(h lockedin.halls, p_me uuid) returns jsonb
language sql stable set search_path = '' as $$
  select jsonb_build_object(
    'id', h.id, 'hall', true, 'mine', h.owner = p_me, 'friend_id', '', 'name', g.name, 'emoji', '👥', 'sec', h.sec, 'silent', h.silent,
    'asked_ago', extract(epoch from now() - h.created_at)::int,
    'me', coalesce((select p.state from lockedin.hall_people p where p.hall_id = h.id and p.user_id = p_me), 'asked'),
    'them', 'run',
    'people', coalesce((select jsonb_agg(jsonb_build_object('id', u.id, 'name', u.name, 'emoji', u.emoji, 'state', p.state, 'sec', p.sec,
                 'ago', extract(epoch from now() - p.at)::int) order by p.joined)
               from lockedin.hall_people p join lockedin.users u on u.id = p.user_id where p.hall_id = h.id and p.user_id <> p_me), '[]'::jsonb))
  from lockedin.groups g where g.id = h.group_id
$$;

-- Somebody studies in it now (news of the last 2 minutes), and there is a place free.
create or replace function lockedin.hall_open(p_id bigint) returns boolean
language sql stable set search_path = '' as $$
  select exists (select 1 from lockedin.hall_people where hall_id = p_id and state in ('run', 'stop') and at > now() - interval '2 minutes')
     and (select count(*) from lockedin.hall_people where hall_id = p_id) < 8
$$;

create or replace function public.li_hall_open(p_secret text, p_group bigint, p_sec int, p_silent boolean) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare v uuid := lockedin.me(p_secret); h lockedin.halls;
begin
  if not exists (select 1 from lockedin.group_members where group_id = p_group and user_id = v) then raise exception 'You are not in this group'; end if;
  if (select count(*) from lockedin.halls where owner = v and created_at > now() - interval '1 hour') >= 10 then raise exception 'You started many rooms. Try again later.'; end if;
  insert into lockedin.halls (group_id, owner, sec, silent)
  values (p_group, v, least(greatest(coalesce(p_sec, 1200), 60), 14400), coalesce(p_silent, true)) returning * into h;
  insert into lockedin.hall_people (hall_id, user_id) values (h.id, v);
  return lockedin.hall_view(h, v);
end $$;

create or replace function public.li_hall_join(p_secret text, p_id bigint) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare v uuid := lockedin.me(p_secret); h lockedin.halls;
begin
  -- The lock on the row keeps two people from taking the last place.
  select * into h from lockedin.halls where id = p_id
     and group_id in (select group_id from lockedin.group_members where user_id = v) for update;
  if h.id is null then raise exception 'This study is over.'; end if;
  if exists (select 1 from lockedin.hall_people where hall_id = p_id and user_id = v) then raise exception 'You were in this room already.'; end if;
  if (select count(*) from lockedin.hall_people where hall_id = p_id) >= 8 then raise exception 'This room is full.'; end if;
  if not lockedin.hall_open(p_id) then raise exception 'This study is over.'; end if;
  insert into lockedin.hall_people (hall_id, user_id) values (p_id, v);
  return lockedin.hall_view(h, v);
end $$;

-- Send my timer and read the others. After my end it only reads.
create or replace function public.li_hall_put(p_secret text, p_id bigint, p_state text, p_sec int) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare v uuid := lockedin.who(p_secret); h lockedin.halls;
begin
  if p_state is null or p_state not in ('run', 'stop', 'done', 'left') then raise exception 'bad state'; end if;
  select * into h from lockedin.halls where id = p_id;
  if h.id is null or not exists (select 1 from lockedin.hall_people where hall_id = p_id and user_id = v) then raise exception 'This study is over.'; end if;
  update lockedin.hall_people set state = p_state, sec = greatest(sec, least(greatest(coalesce(p_sec, 0), 0), h.sec)), at = now()
   where hall_id = p_id and user_id = v and state not in ('done', 'left');
  return lockedin.hall_view(h, v);
end $$;

-- ---------------------------------------------------------------- the same time each week, with a friend
create table if not exists lockedin.study_dates (
  id         bigint generated always as identity primary key,
  a          uuid not null references lockedin.users(id) on delete cascade,  -- who asked
  b          uuid not null references lockedin.users(id) on delete cascade,
  days       int  not null check (days between 1 and 127),                   -- bit 0 = Monday
  at_min     int  not null check (at_min between 0 and 1439),
  tz         text not null,                                                  -- the time is in this zone, for both
  sec        int  not null check (sec between 60 and 14400),
  silent     boolean not null default true,
  accepted   boolean not null default false,
  rev        int  not null default 1,                                        -- a change counts as a new question
  since      date not null default current_date,
  check (a <> b)
);
create unique index if not exists study_dates_pair on lockedin.study_dates (least(a, b), greatest(a, b));
create index if not exists study_dates_a on lockedin.study_dates (a);
create index if not exists study_dates_b on lockedin.study_dates (b);
create table if not exists lockedin.study_date_days (
  date_id bigint not null references lockedin.study_dates(id) on delete cascade,
  user_id uuid   not null references lockedin.users(id) on delete cascade,
  day     date   not null,
  primary key (date_id, user_id, day)
);
create index if not exists study_date_days_user on lockedin.study_date_days (user_id);
alter table lockedin.study_dates enable row level security;
alter table lockedin.study_date_days enable row level security;
-- A session that came from a fixed time.
alter table lockedin.studies add column if not exists date_id bigint references lockedin.study_dates(id) on delete set null;
create index if not exists studies_date on lockedin.studies (date_id);

-- Days in a row on which both studied. Days that are not in the plan do not break it. Today counts only when it is done.
create or replace function lockedin.date_streak(d lockedin.study_dates) returns int
language plpgsql stable set search_path = '' as $$
declare x date := (now() at time zone d.tz)::date; t date := x; n int := 0;
begin
  while x >= d.since and n < 1000 loop
    if (d.days >> (extract(isodow from x)::int - 1)) & 1 = 1 then
      if (select count(*) from lockedin.study_date_days where date_id = d.id and day = x) >= 2 then n := n + 1;
      elsif x < t then return n; end if;
    end if;
    x := x - 1;
  end loop;
  return n;
end $$;

create or replace function lockedin.date_view(d lockedin.study_dates, p_me uuid) returns jsonb
language sql stable set search_path = '' as $$
  select jsonb_build_object('id', d.id, 'mine', d.a = p_me, 'friend_id', f.id, 'name', f.name, 'emoji', f.emoji,
    'days', d.days, 'at_min', d.at_min, 'tz', d.tz, 'sec', d.sec, 'silent', d.silent, 'accepted', d.accepted, 'rev', d.rev,
    'streak', case when d.accepted then lockedin.date_streak(d) else 0 end,
    'me_last', (select max(day) from lockedin.study_date_days where date_id = d.id and user_id = p_me),
    'them_last', (select max(day) from lockedin.study_date_days where date_id = d.id and user_id = f.id))
  from lockedin.users f where f.id = case when d.a = p_me then d.b else d.a end
$$;

-- Ask for a fixed time. There is one for each pair: a second question changes it, and the friend must say yes again.
create or replace function public.li_date_ask(p_secret text, p_to uuid, p_days int, p_at int, p_tz text, p_sec int, p_silent boolean) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare v uuid := lockedin.me(p_secret); d lockedin.study_dates;
begin
  if not exists (select 1 from lockedin.friends where a = v and b = p_to) then raise exception 'Not your friend'; end if;
  if p_days is null or p_days not between 1 and 127 or p_at is null or p_at not between 0 and 1439 then raise exception 'Choose the days and the time.'; end if;
  if not exists (select 1 from pg_catalog.pg_timezone_names where name = p_tz) then raise exception 'The server does not know your time zone.'; end if;
  perform pg_advisory_xact_lock(hashtext('lockedin.date:' || least(v, p_to) || greatest(v, p_to)));
  update lockedin.study_dates set a = v, b = p_to, days = p_days, at_min = p_at, tz = p_tz, sec = least(greatest(coalesce(p_sec, 1200), 60), 14400),
    silent = coalesce(p_silent, true), accepted = false, rev = rev + 1
   where least(a, b) = least(v, p_to) and greatest(a, b) = greatest(v, p_to) returning * into d;
  if d.id is null then
    insert into lockedin.study_dates (a, b, days, at_min, tz, sec, silent, since)
    values (v, p_to, p_days, p_at, p_tz, least(greatest(coalesce(p_sec, 1200), 60), 14400), coalesce(p_silent, true), (now() at time zone p_tz)::date) returning * into d;
  end if;
  return lockedin.date_view(d, v);
end $$;

-- Say yes to the question of a friend. "No" deletes the fixed time, for both.
create or replace function public.li_date_answer(p_secret text, p_id bigint, p_yes boolean) returns void
language plpgsql security definer set search_path = '' as $$
declare v uuid := lockedin.me(p_secret);
begin
  if p_yes then
    update lockedin.study_dates set accepted = true where id = p_id and b = v;
    if not found then raise exception 'Your friend took this back.'; end if;
  else delete from lockedin.study_dates where id = p_id and v in (a, b); end if;
end $$;

-- I studied on this day (a date in the zone of the plan).
create or replace function public.li_date_done(p_secret text, p_id bigint, p_day date) returns void
language plpgsql security definer set search_path = '' as $$
declare v uuid := lockedin.who(p_secret); d lockedin.study_dates;
begin
  select * into d from lockedin.study_dates where id = p_id and v in (a, b) and accepted;
  if d.id is null or p_day is null or p_day not between (now() at time zone d.tz)::date - 3 and (now() at time zone d.tz)::date then return; end if;
  insert into lockedin.study_date_days (date_id, user_id, day) values (p_id, v, p_day) on conflict do nothing;
end $$;

-- It is time. The first one opens the session and their timer starts. The second one gets the same session, and starts in it.
create or replace function public.li_date_join(p_secret text, p_id bigint) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare v uuid := lockedin.me(p_secret); d lockedin.study_dates; s lockedin.studies; o uuid;
begin
  select * into d from lockedin.study_dates where id = p_id and v in (a, b) and accepted for update;
  if d.id is null then raise exception 'Your friend took this back.'; end if;
  o := case when d.a = v then d.b else d.a end;
  select * into s from lockedin.studies where date_id = p_id and a = v and a_state = 'wait' and start_at is not null and ended_at is null
     and start_at > now() - make_interval(secs => sec) order by id desc limit 1;
  if s.id is not null then return lockedin.study_view(s, v); end if;
  if (select count(*) from lockedin.studies where date_id = p_id and created_at > now() - interval '1 hour') >= 10 then raise exception 'You asked many times. Try again later.'; end if;
  insert into lockedin.studies (a, b, sec, silent, b_state, start_at, date_id) values (o, v, d.sec, d.silent, 'in', now(), p_id) returning * into s;
  return lockedin.study_view(s, v);
end $$;

-- The same as in lockedin_study.sql, and "date" says that the session came from a fixed time.
create or replace function lockedin.study_view(s lockedin.studies, p_me uuid) returns jsonb
language sql stable set search_path = '' as $$
  select jsonb_build_object(
    'id', s.id, 'mine', s.a = p_me, 'friend_id', f.id, 'name', f.name, 'emoji', f.emoji, 'sec', s.sec, 'silent', s.silent,
    'asked_ago', extract(epoch from now() - s.created_at)::int,
    'start_ago', extract(epoch from now() - s.start_at)::int,
    'me', case when s.a = p_me then s.a_state else s.b_state end,
    'them', case when s.a = p_me then s.b_state else s.a_state end,
    'them_sec', case when s.a = p_me then s.b_sec else s.a_sec end,
    'them_ago', extract(epoch from now() - case when s.a = p_me then s.b_at else s.a_at end)::int,
    'date', s.date_id is not null)
  from lockedin.users f where f.id = case when s.a = p_me then s.b else s.a end
$$;

-- All that waits for me, in one request: invites of friends, open rooms of my groups, and fixed times.
create or replace function public.li_study_all(p_secret text) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare v uuid := lockedin.who(p_secret);
begin
  delete from lockedin.halls where created_at < now() - interval '1 day';
  return jsonb_build_object(
    'studies', public.li_studies(p_secret),
    'halls', (select coalesce(jsonb_agg(lockedin.hall_view(h, v) order by h.id desc), '[]'::jsonb) from lockedin.halls h
               where h.group_id in (select group_id from lockedin.group_members where user_id = v)
                 and not exists (select 1 from lockedin.hall_people p where p.hall_id = h.id and p.user_id = v)
                 and lockedin.hall_open(h.id)),
    'dates', (select coalesce(jsonb_agg(lockedin.date_view(d, v) order by d.id), '[]'::jsonb) from lockedin.study_dates d where v in (d.a, d.b)));
end $$;

-- The same as in lockedin_study.sql, and the fixed time goes too.
create or replace function public.li_remove_friend(p_secret text, p_id uuid) returns void
language plpgsql security definer set search_path = '' as $$
declare v uuid := lockedin.me(p_secret);
begin
  delete from lockedin.friends where (a = v and b = p_id) or (a = p_id and b = v);
  delete from lockedin.challenges where (a = v and b = p_id) or (a = p_id and b = v);
  delete from lockedin.studies where (a = v and b = p_id) or (a = p_id and b = v);
  delete from lockedin.study_dates where (a = v and b = p_id) or (a = p_id and b = v);
end $$;

revoke all on function lockedin.hall_view(lockedin.halls, uuid), lockedin.hall_open(bigint), lockedin.date_streak(lockedin.study_dates),
  lockedin.date_view(lockedin.study_dates, uuid), lockedin.study_view(lockedin.studies, uuid) from public, anon, authenticated;
revoke all on function public.li_hall_open(text, bigint, int, boolean), public.li_hall_join(text, bigint), public.li_hall_put(text, bigint, text, int),
  public.li_date_ask(text, uuid, int, int, text, int, boolean), public.li_date_answer(text, bigint, boolean), public.li_date_done(text, bigint, date),
  public.li_date_join(text, bigint), public.li_study_all(text) from public, anon, authenticated;
grant execute on function public.li_hall_open(text, bigint, int, boolean), public.li_hall_join(text, bigint), public.li_hall_put(text, bigint, text, int),
  public.li_date_ask(text, uuid, int, int, text, int, boolean), public.li_date_answer(text, bigint, boolean), public.li_date_done(text, bigint, date),
  public.li_date_join(text, bigint), public.li_study_all(text) to anon;
