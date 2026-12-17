-- LockedIn build 63: study with a friend. Two friends study at the same time and see each other's timer.
-- Same rules as lockedin.sql: private tables, and the app only calls public li_* functions.
-- The server never gets the subject. It deletes each session after one day.

create table if not exists lockedin.studies (
  id         bigint generated always as identity primary key,
  a          uuid not null references lockedin.users(id) on delete cascade,  -- who asked
  b          uuid not null references lockedin.users(id) on delete cascade,
  sec        int  not null check (sec between 60 and 14400),
  silent     boolean not null default true,
  -- wait = asked the friend, asked = must answer, no = refused, in = said yes, run / stop = the timer, done, left = ended early
  a_state    text not null default 'wait'  check (a_state in ('wait', 'run', 'stop', 'done', 'left')),
  b_state    text not null default 'asked' check (b_state in ('asked', 'no', 'in', 'run', 'stop', 'done', 'left')),
  a_sec      int  not null default 0,
  b_sec      int  not null default 0,
  a_at       timestamptz not null default now(),
  b_at       timestamptz not null default now(),
  created_at timestamptz not null default now(),
  start_at   timestamptz,                                                    -- the friend said yes
  ended_at   timestamptz,
  check (a <> b)
);
create index if not exists studies_a on lockedin.studies (a);
create index if not exists studies_b on lockedin.studies (b);
create index if not exists studies_created on lockedin.studies (created_at);
alter table lockedin.studies enable row level security;

-- Like lockedin.me, but it does not change "last seen". The phone asks for invites each minute,
-- and friends must not see each time that the screen is on.
create or replace function lockedin.who(p_secret text) returns uuid
language plpgsql stable security definer set search_path = '' as $$
declare v uuid;
begin
  if p_secret is null or char_length(p_secret) < 32 then raise exception 'bad secret'; end if;
  select id into v from lockedin.users where secret_hash = encode(extensions.digest(p_secret, 'sha256'), 'hex');
  if v is null then raise exception 'not registered'; end if;
  return v;
end $$;

-- One session, as [p_me] sees it. Times are "seconds ago", because the clocks of phones are different.
create or replace function lockedin.study_view(s lockedin.studies, p_me uuid) returns jsonb
language sql stable set search_path = '' as $$
  select jsonb_build_object(
    'id', s.id, 'mine', s.a = p_me, 'friend_id', f.id, 'name', f.name, 'emoji', f.emoji, 'sec', s.sec, 'silent', s.silent,
    'asked_ago', extract(epoch from now() - s.created_at)::int,
    'start_ago', extract(epoch from now() - s.start_at)::int,
    'me', case when s.a = p_me then s.a_state else s.b_state end,
    'them', case when s.a = p_me then s.b_state else s.a_state end,
    'them_sec', case when s.a = p_me then s.b_sec else s.a_sec end,
    'them_ago', extract(epoch from now() - case when s.a = p_me then s.b_at else s.a_at end)::int)
  from lockedin.users f where f.id = case when s.a = p_me then s.b else s.a end
$$;

-- My invites (15 minutes), the session that is on, and a "no" from a friend (10 minutes).
create or replace function public.li_studies(p_secret text) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare v uuid := lockedin.who(p_secret); r jsonb;
begin
  delete from lockedin.studies where created_at < now() - interval '1 day';
  select coalesce(jsonb_agg(lockedin.study_view(s, v) order by s.id desc), '[]'::jsonb) into r
    from lockedin.studies s
   where v in (s.a, s.b)
     and case when s.a = v then s.a_state else s.b_state end in ('wait', 'asked', 'in', 'run', 'stop')
     and ((s.ended_at is null and s.start_at is null and s.created_at > now() - interval '15 minutes')
       or (s.ended_at is null and s.start_at > now() - make_interval(secs => s.sec) - interval '3 hours')
       or (s.a = v and s.b_state = 'no' and s.ended_at > now() - interval '10 minutes'));
  return r;
end $$;

-- Ask a friend to study now. A new question replaces my old one.
create or replace function public.li_study_ask(p_secret text, p_to uuid, p_sec int, p_silent boolean) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare v uuid := lockedin.me(p_secret); s lockedin.studies;
begin
  if not exists (select 1 from lockedin.friends where a = v and b = p_to) then raise exception 'Not your friend'; end if;
  perform pg_advisory_xact_lock(hashtext('lockedin.study:' || least(v, p_to) || greatest(v, p_to)));
  if exists (select 1 from lockedin.studies where a = p_to and b = v and start_at is null and ended_at is null
             and created_at > now() - interval '15 minutes') then
    raise exception 'Your friend already asked you. Say yes to that invite.';
  end if;
  if (select count(*) from lockedin.studies where a = v and b = p_to and created_at > now() - interval '1 hour') >= 6
     or (select count(*) from lockedin.studies where a = v and created_at > now() - interval '1 hour') >= 20 then
    raise exception 'You asked many times. Try again later.';
  end if;
  update lockedin.studies set ended_at = now(), a_state = 'left' where a = v and start_at is null and ended_at is null;
  insert into lockedin.studies (a, b, sec, silent)
  values (v, p_to, least(greatest(coalesce(p_sec, 1200), 60), 14400), coalesce(p_silent, true)) returning * into s;
  return lockedin.study_view(s, v);
end $$;

-- Say yes or no. For the one who asked: "no" takes the question back, or clears the answer "no" of the friend.
create or replace function public.li_study_answer(p_secret text, p_id bigint, p_yes boolean) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare v uuid := lockedin.me(p_secret); s lockedin.studies;
begin
  if p_yes then
    update lockedin.studies set start_at = now(), b_state = 'in', b_at = now()
     where id = p_id and b = v and start_at is null and ended_at is null and created_at > now() - interval '15 minutes' returning * into s;
    if s.id is null then raise exception 'This invite is over.'; end if;
    return lockedin.study_view(s, v);
  end if;
  update lockedin.studies set b_state = 'no', b_at = now(), ended_at = now() where id = p_id and b = v and start_at is null and ended_at is null;
  update lockedin.studies set a_state = 'left', a_at = now(), ended_at = coalesce(ended_at, now()) where id = p_id and a = v and a_state = 'wait';
  return null;
end $$;

-- Send my timer and read my friend's timer. After my end it only reads.
create or replace function public.li_study_put(p_secret text, p_id bigint, p_state text, p_sec int) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare v uuid := lockedin.who(p_secret); s lockedin.studies; n int;
begin
  if p_state is null or p_state not in ('run', 'stop', 'done', 'left') then raise exception 'bad state'; end if;
  select * into s from lockedin.studies where id = p_id and v in (a, b) for update;
  if s.id is null or s.start_at is null then raise exception 'This study is over.'; end if;
  n := least(greatest(coalesce(p_sec, 0), 0), s.sec);
  if s.a = v and s.a_state not in ('done', 'left') then
    s.a_state := p_state; s.a_sec := greatest(s.a_sec, n); s.a_at := now();
  elsif s.b = v and s.b_state not in ('done', 'left') then
    s.b_state := p_state; s.b_sec := greatest(s.b_sec, n); s.b_at := now();
  end if;
  -- Over for both. If the one who asked never came, it is over when the friend ends.
  if s.ended_at is null and s.b_state in ('done', 'left') and s.a_state in ('done', 'left', 'wait') then s.ended_at := now(); end if;
  update lockedin.studies set a_state = s.a_state, a_sec = s.a_sec, a_at = s.a_at,
    b_state = s.b_state, b_sec = s.b_sec, b_at = s.b_at, ended_at = s.ended_at where id = s.id;
  return lockedin.study_view(s, v);
end $$;

-- The same as in lockedin_together.sql, and their study sessions go too.
create or replace function public.li_remove_friend(p_secret text, p_id uuid) returns void
language plpgsql security definer set search_path = '' as $$
declare v uuid := lockedin.me(p_secret);
begin
  delete from lockedin.friends where (a = v and b = p_id) or (a = p_id and b = v);
  delete from lockedin.challenges where (a = v and b = p_id) or (a = p_id and b = v);
  delete from lockedin.studies where (a = v and b = p_id) or (a = p_id and b = v);
end $$;

revoke all on function lockedin.who(text), lockedin.study_view(lockedin.studies, uuid) from public, anon, authenticated;
revoke all on function public.li_studies(text), public.li_study_ask(text, uuid, int, boolean), public.li_study_answer(text, bigint, boolean),
  public.li_study_put(text, bigint, text, int) from public, anon, authenticated;
grant execute on function public.li_studies(text), public.li_study_ask(text, uuid, int, boolean), public.li_study_answer(text, bigint, boolean),
  public.li_study_put(text, bigint, text, int) to anon;
