-- LockedIn build 66: instant notices with Firebase Cloud Messaging.
-- A trigger sees the news -> lockedin.push -> pg_net -> the edge function li-push -> Google -> the phone.
-- Google gets only the ID of the app on that phone and one word (the kind of news). The phone then asks this server for the rest.
-- Same rules as lockedin.sql: private tables, and the app only calls public li_* functions.

create table if not exists lockedin.push_ids (
  user_id uuid primary key references lockedin.users(id) on delete cascade,
  fid     text not null unique check (fid ~ '^[A-Za-z0-9_-]{10,64}$'),   -- Firebase Installation ID
  study   boolean not null default true,                                 -- wants study invites
  at      timestamptz not null default now(),
  hour    timestamptz not null default now(),                            -- at most 40 messages an hour for each phone
  sent    int not null default 0
);
alter table lockedin.push_ids enable row level security;

-- This phone can get messages. Null = no more messages.
create or replace function public.li_push_set(p_secret text, p_fid text, p_study boolean) returns void
language plpgsql security definer set search_path = '' as $$
declare v uuid := lockedin.who(p_secret);
begin
  if p_fid is null then delete from lockedin.push_ids where user_id = v; return; end if;
  if p_fid !~ '^[A-Za-z0-9_-]{10,64}$' then raise exception 'bad id'; end if;
  -- The same phone with a new profile.
  delete from lockedin.push_ids where fid = p_fid and user_id <> v;
  insert into lockedin.push_ids (user_id, fid, study) values (v, p_fid, coalesce(p_study, true))
  on conflict (user_id) do update set fid = excluded.fid, study = excluded.study, at = now();
end $$;

-- Sends one word to the phones of [p_to]. [p_high] wakes the phone: only for news that shows a notice.
-- It never stops the work that called it: without a push, the phone still finds the news itself.
create or replace function lockedin.push(p_to uuid[], p_kind text, p_high boolean) returns void
language plpgsql security definer set search_path = '' as $$
declare f text[]; h text;
begin
  perform 1 from lockedin.push_ids where user_id = any(p_to) order by user_id for update;
  with u as (
    update lockedin.push_ids set sent = case when hour < now() - interval '1 hour' then 1 else sent + 1 end,
                                 hour = case when hour < now() - interval '1 hour' then now() else hour end
     where user_id = any(p_to) and (study or p_kind <> 'study') and (sent < 40 or hour < now() - interval '1 hour')
    returning fid)
  select array_agg(fid) into f from u;
  if f is null then return; end if;
  select decrypted_secret into h from vault.decrypted_secrets where name = 'lipush_hook';
  if h is null then return; end if;
  perform net.http_post(url := 'https://hxoxivbfxzrkszwevjin.supabase.co/functions/v1/li-push',
    body := jsonb_build_object('fids', to_jsonb(f), 'k', p_kind, 'high', p_high),
    headers := jsonb_build_object('Content-Type', 'application/json', 'x-li-hook', h), timeout_milliseconds := 15000);
exception when others then raise warning 'lockedin.push: %', sqlerrm;
end $$;

-- ---------------------------------------------------------------- what is news

create or replace function lockedin.on_study() returns trigger
language plpgsql security definer set search_path = '' as $$
begin
  if tg_op = 'INSERT' then
    -- A question, or a fixed time that the friend (b) opened.
    perform lockedin.push(array[case when new.start_at is null then new.b else new.a end], 'study', true);
  elsif new.start_at is not null or new.b_state = 'no' then perform lockedin.push(array[new.a], 'study', true);
  else perform lockedin.push(array[new.b], 'study', false);   -- taken back: the notice goes away
  end if;
  return null;
end $$;
create or replace trigger li_push_new after insert on lockedin.studies for each row execute function lockedin.on_study();
create or replace trigger li_push_answer after update on lockedin.studies for each row
  when (old.start_at is null and old.ended_at is null and (new.start_at is not null or new.ended_at is not null))
  execute function lockedin.on_study();

create or replace function lockedin.on_hall() returns trigger
language plpgsql security definer set search_path = '' as $$
begin
  perform lockedin.push(array(select user_id from lockedin.group_members where group_id = new.group_id and user_id <> new.owner), 'study', true);
  return null;
end $$;
create or replace trigger li_push_new after insert on lockedin.halls for each row execute function lockedin.on_hall();

create or replace function lockedin.on_date() returns trigger
language plpgsql security definer set search_path = '' as $$
begin
  if tg_op = 'DELETE' then perform lockedin.push(array[old.a, old.b], 'study', false);
  elsif tg_op = 'UPDATE' and new.accepted and not old.accepted then perform lockedin.push(array[new.a], 'study', true);
  elsif tg_op = 'INSERT' or new.rev <> old.rev then perform lockedin.push(array[new.b], 'study', true);
  end if;
  return null;
end $$;
create or replace trigger li_push_new after insert or update or delete on lockedin.study_dates for each row execute function lockedin.on_date();

create or replace function lockedin.on_cheer() returns trigger
language plpgsql security definer set search_path = '' as $$
begin
  perform lockedin.push(array[new.to_id], case when new.note is null then 'cheer' else 'alert' end, true);
  return null;
end $$;
create or replace trigger li_push_new after insert on lockedin.cheers for each row execute function lockedin.on_cheer();

create or replace function lockedin.on_challenge() returns trigger
language plpgsql security definer set search_path = '' as $$
begin
  if tg_op = 'INSERT' then perform lockedin.push(array[new.b], 'challenge', true);
  elsif old.start_day is null and new.start_day is not null then perform lockedin.push(array[new.a], 'challenge', true);
  end if;
  return null;
end $$;
create or replace trigger li_push_new after insert or update of start_day on lockedin.challenges for each row execute function lockedin.on_challenge();

-- ---------------------------------------------------------------- only for the edge function li-push (service_role)

-- Vault: lipush_key = the key file of the Firebase service account, lipush_hook = the password between the database and li-push.
create or replace function public.li_push_secrets() returns jsonb
language sql stable security definer set search_path = '' as $$
  select coalesce(jsonb_object_agg(name, decrypted_secret), '{}'::jsonb) from vault.decrypted_secrets where name in ('lipush_key', 'lipush_hook')
$$;
-- Google says that the app is not on these phones any more.
create or replace function public.li_push_gone(p_fids text[]) returns void
language sql security definer set search_path = '' as $$ delete from lockedin.push_ids where fid = any(p_fids) $$;

-- ---------------------------------------------------------------- a push must not change "last seen": lockedin.who, not lockedin.me
create or replace function public.li_inbox(p_secret text) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare v uuid := lockedin.who(p_secret); r jsonb;
begin
  select coalesce(jsonb_agg(jsonb_build_object('name', u.name, 'emoji', c.emoji, 'from_emoji', u.emoji, 'at', c.created_at, 'note', c.note)
                            order by c.created_at), '[]'::jsonb)
    into r
    from lockedin.cheers c join lockedin.users u on u.id = c.from_id
   where c.to_id = v and not c.seen;
  update lockedin.cheers set seen = true where to_id = v and not seen;
  delete from lockedin.cheers where created_at < now() - interval '30 days';
  return r;
end $$;

create or replace function public.li_challenges(p_secret text) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare v uuid := lockedin.who(p_secret); r jsonb;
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

revoke all on function lockedin.push(uuid[], text, boolean), lockedin.on_study(), lockedin.on_hall(), lockedin.on_date(), lockedin.on_cheer(),
  lockedin.on_challenge() from public, anon, authenticated;
revoke all on function public.li_push_set(text, text, boolean), public.li_push_secrets(), public.li_push_gone(text[]) from public, anon, authenticated;
grant execute on function public.li_push_set(text, text, boolean) to anon;
grant execute on function public.li_push_secrets(), public.li_push_gone(text[]) to service_role;
