-- LockedIn Pro: license keys, free trial, AI quota, encrypted cloud backup,
-- accountability partner and study groups. Same rules as lockedin.sql:
-- tables live in the private "lockedin" schema; the app only calls public li_* functions.

-- ---------------------------------------------------------------- licenses

create table if not exists lockedin.licenses (
  id          bigint generated always as identity primary key,
  key_hash    text not null unique,
  kind        text not null check (kind in ('pro', 'trial')),
  expires_at  timestamptz,                -- null = lifetime
  device_hash text unique,                -- trials only: one trial per phone
  note        text,
  created_at  timestamptz not null default now()
);

create table if not exists lockedin.ai_usage (
  license_id bigint not null references lockedin.licenses(id) on delete cascade,
  day        date not null,
  n          int  not null default 0,
  primary key (license_id, day)
);

-- The blob is encrypted on the phone with a key made from the license key. The server cannot read it.
create table if not exists lockedin.backups (
  license_id bigint primary key references lockedin.licenses(id) on delete cascade,
  blob       text not null,
  size       int  not null,
  updated_at timestamptz not null default now()
);

alter table lockedin.licenses enable row level security;
alter table lockedin.ai_usage enable row level security;
alter table lockedin.backups enable row level security;

create or replace function lockedin.key_hash(p_key text) returns text
language sql immutable set search_path = '' as $$
  select encode(extensions.digest(upper(trim(coalesce(p_key, ''))), 'sha256'), 'hex')
$$;

-- LI-XXXX-XXXX-XXXX (32 letters and digits that are easy to read: no 0, O, 1, I).
create or replace function lockedin.new_key() returns text
language plpgsql volatile set search_path = '' as $$
declare a text := '23456789ABCDEFGHJKLMNPQRSTUVWXYZ'; b bytea := extensions.gen_random_bytes(12); s text := 'LI'; i int;
begin
  for i in 0..11 loop
    if i % 4 = 0 then s := s || '-'; end if;
    s := s || substr(a, (get_byte(b, i) % 32) + 1, 1);
  end loop;
  return s;
end $$;

-- A valid, unexpired license, or an error.
create or replace function lockedin.license(p_key text) returns lockedin.licenses
language plpgsql stable security definer set search_path = '' as $$
declare l lockedin.licenses;
begin
  select * into l from lockedin.licenses where key_hash = lockedin.key_hash(p_key);
  if l.id is null then raise exception 'That key is not valid'; end if;
  if l.expires_at is not null and l.expires_at < now() then raise exception 'This Pro key has expired'; end if;
  return l;
end $$;

-- Owner only (SQL editor): select lockedin.make_key('pro', null, 'note');  -- null days = lifetime
create or replace function lockedin.make_key(p_kind text default 'pro', p_days int default null, p_note text default null) returns text
language plpgsql volatile set search_path = '' as $$
declare k text := lockedin.new_key();
begin
  insert into lockedin.licenses (key_hash, kind, expires_at, note)
  values (lockedin.key_hash(k), p_kind,
          case when p_days is null then null else now() + make_interval(days => p_days) end, p_note);
  return k;
end $$;

create or replace function public.li_trial(p_device text) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare dh text; k text; e timestamptz := now() + interval '7 days';
begin
  if p_device is null or char_length(p_device) < 16 then raise exception 'bad device'; end if;
  dh := encode(extensions.digest(p_device, 'sha256'), 'hex');
  if exists (select 1 from lockedin.licenses where device_hash = dh) then
    raise exception 'You already used the free trial on this phone';
  end if;
  k := lockedin.new_key();
  insert into lockedin.licenses (key_hash, kind, expires_at, device_hash) values (lockedin.key_hash(k), 'trial', e, dh);
  return jsonb_build_object('key', k, 'kind', 'trial', 'expires_at', e);
end $$;

create or replace function public.li_license(p_key text) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare l lockedin.licenses := lockedin.license(p_key);
begin
  return jsonb_build_object('kind', l.kind, 'expires_at', l.expires_at);
end $$;

-- Called only by the li-ai edge function (service role). Counts one AI request.
create or replace function public.li_ai_use(p_key text) returns int
language plpgsql security definer set search_path = '' as $$
declare l lockedin.licenses := lockedin.license(p_key); n int; cap int;
begin
  cap := case when l.kind = 'trial' then 25 else 80 end;
  insert into lockedin.ai_usage (license_id, day, n) values (l.id, (now() at time zone 'utc')::date, 1)
  on conflict (license_id, day) do update set n = lockedin.ai_usage.n + 1
  returning lockedin.ai_usage.n into n;
  if n > cap then raise exception 'Daily AI limit reached. It resets tomorrow.'; end if;
  delete from lockedin.ai_usage where day < (now() at time zone 'utc')::date - 40;
  return n;
end $$;

create or replace function public.li_backup_put(p_key text, p_blob text) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare l lockedin.licenses := lockedin.license(p_key); t timestamptz := now();
begin
  if p_blob is null or char_length(p_blob) < 32 then raise exception 'Empty backup'; end if;
  if char_length(p_blob) > 12000000 then raise exception 'The backup is too big for the cloud (over 9 MB)'; end if;
  insert into lockedin.backups (license_id, blob, size, updated_at) values (l.id, p_blob, char_length(p_blob), t)
  on conflict (license_id) do update set blob = excluded.blob, size = excluded.size, updated_at = t;
  return jsonb_build_object('updated_at', t, 'size', char_length(p_blob));
end $$;

create or replace function public.li_backup_get(p_key text) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare l lockedin.licenses := lockedin.license(p_key); b lockedin.backups;
begin
  select * into b from lockedin.backups where license_id = l.id;
  if b.license_id is null then raise exception 'No cloud backup yet'; end if;
  return jsonb_build_object('blob', b.blob, 'updated_at', b.updated_at, 'size', b.size);
end $$;

create or replace function public.li_backup_info(p_key text) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare l lockedin.licenses := lockedin.license(p_key); b lockedin.backups;
begin
  select * into b from lockedin.backups where license_id = l.id;
  if b.license_id is null then return null; end if;
  return jsonb_build_object('updated_at', b.updated_at, 'size', b.size);
end $$;

-- ---------------------------------------------------------------- accountability partner

alter table lockedin.users add column if not exists partner_id uuid references lockedin.users(id) on delete set null;
alter table lockedin.cheers add column if not exists note text check (char_length(note) <= 80);

create or replace function public.li_set_partner(p_secret text, p_key text, p_id uuid) returns void
language plpgsql security definer set search_path = '' as $$
declare v uuid := lockedin.me(p_secret);
begin
  if p_id is not null then
    perform lockedin.license(p_key);
    if not exists (select 1 from lockedin.friends where a = v and b = p_id) then raise exception 'Not your friend'; end if;
  end if;
  update lockedin.users set partner_id = p_id where id = v;
end $$;

-- Tell my partner that I gave up early. At most one alert every 10 minutes.
create or replace function public.li_alert(p_secret text, p_note text) returns void
language plpgsql security definer set search_path = '' as $$
declare v uuid := lockedin.me(p_secret); p uuid;
begin
  select partner_id into p from lockedin.users where id = v;
  if p is null then return; end if;
  if exists (select 1 from lockedin.cheers where from_id = v and to_id = p and note is not null
             and created_at > now() - interval '10 minutes') then return; end if;
  insert into lockedin.cheers (from_id, to_id, emoji, note) values (v, p, '🚨', left(coalesce(p_note, 'gave up early'), 80));
end $$;

create or replace function public.li_inbox(p_secret text) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare v uuid := lockedin.me(p_secret); r jsonb;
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

create or replace function public.li_friends(p_secret text) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare v uuid := lockedin.me(p_secret); p uuid;
begin
  select partner_id into p from lockedin.users where id = v;
  return coalesce((
    select jsonb_agg(lockedin.public_user(u, v) || jsonb_build_object('partner', coalesce(u.id = p, false)) order by
             coalesce((select xp from lockedin.week_xp w where w.user_id = u.id and w.week = lockedin.week_now()), 0) desc)
      from lockedin.users u
     where u.id = v or u.id in (select b from lockedin.friends where a = v)), '[]'::jsonb);
end $$;

-- ---------------------------------------------------------------- study groups

create table if not exists lockedin.groups (
  id         bigint generated always as identity primary key,
  code       text not null unique,
  name       text not null check (char_length(name) between 1 and 30),
  owner      uuid references lockedin.users(id) on delete set null,
  created_at timestamptz not null default now()
);
create table if not exists lockedin.group_members (
  group_id bigint not null references lockedin.groups(id) on delete cascade,
  user_id  uuid   not null references lockedin.users(id) on delete cascade,
  primary key (group_id, user_id)
);
create index if not exists group_members_user on lockedin.group_members (user_id);
create index if not exists groups_owner on lockedin.groups (owner);
alter table lockedin.groups enable row level security;
alter table lockedin.group_members enable row level security;

create or replace function public.li_group_create(p_secret text, p_key text, p_name text) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare v uuid := lockedin.me(p_secret); c text; i int := 0; gid bigint;
begin
  perform lockedin.license(p_key);
  if (select count(*) from lockedin.groups where owner = v) >= 10 then raise exception 'You can make 10 groups at most'; end if;
  loop
    c := upper(substr(translate(encode(extensions.gen_random_bytes(8), 'base64'), '+/=0O1Il', ''), 1, 6));
    exit when char_length(c) = 6 and not exists (select 1 from lockedin.groups where code = c);
    i := i + 1; if i > 20 then raise exception 'code'; end if;
  end loop;
  insert into lockedin.groups (code, name, owner)
  values (c, left(coalesce(nullif(trim(p_name), ''), 'Study group'), 30), v) returning id into gid;
  insert into lockedin.group_members (group_id, user_id) values (gid, v);
  return jsonb_build_object('id', gid, 'code', c);
end $$;

create or replace function public.li_group_join(p_secret text, p_code text) returns void
language plpgsql security definer set search_path = '' as $$
declare v uuid := lockedin.me(p_secret); g lockedin.groups;
begin
  select * into g from lockedin.groups where code = upper(trim(p_code));
  if g.id is null then raise exception 'No group has that code'; end if;
  if (select count(*) from lockedin.group_members where group_id = g.id) >= 50 then raise exception 'That group is full'; end if;
  if (select count(*) from lockedin.group_members where user_id = v) >= 20 then raise exception 'You are in 20 groups already'; end if;
  insert into lockedin.group_members (group_id, user_id) values (g.id, v) on conflict do nothing;
end $$;

create or replace function public.li_group_leave(p_secret text, p_id bigint) returns void
language plpgsql security definer set search_path = '' as $$
declare v uuid := lockedin.me(p_secret);
begin
  delete from lockedin.group_members where group_id = p_id and user_id = v;
  delete from lockedin.groups g where g.id = p_id and not exists (select 1 from lockedin.group_members m where m.group_id = p_id);
end $$;

create or replace function public.li_groups(p_secret text) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare v uuid := lockedin.me(p_secret);
begin
  return coalesce((
    select jsonb_agg(jsonb_build_object(
             'id', g.id, 'name', g.name, 'code', g.code, 'owner', g.owner = v,
             'members', (select jsonb_agg(lockedin.public_user(u, v) order by
                           coalesce((select xp from lockedin.week_xp w where w.user_id = u.id and w.week = lockedin.week_now()), 0) desc)
                           from lockedin.group_members m join lockedin.users u on u.id = m.user_id
                          where m.group_id = g.id))
           order by g.created_at)
      from lockedin.groups g
     where g.id in (select group_id from lockedin.group_members where user_id = v)), '[]'::jsonb);
end $$;

-- ---------------------------------------------------------------- grants

revoke all on all functions in schema lockedin from public, anon, authenticated;
revoke all on function public.li_trial(text), public.li_license(text), public.li_ai_use(text),
  public.li_backup_put(text, text), public.li_backup_get(text), public.li_backup_info(text),
  public.li_set_partner(text, text, uuid), public.li_alert(text, text), public.li_inbox(text), public.li_friends(text),
  public.li_group_create(text, text, text), public.li_group_join(text, text), public.li_group_leave(text, bigint),
  public.li_groups(text) from public, authenticated;
grant execute on function public.li_trial(text), public.li_license(text),
  public.li_backup_put(text, text), public.li_backup_get(text), public.li_backup_info(text),
  public.li_set_partner(text, text, uuid), public.li_alert(text, text), public.li_inbox(text), public.li_friends(text),
  public.li_group_create(text, text, text), public.li_group_join(text, text), public.li_group_leave(text, bigint),
  public.li_groups(text) to anon;
-- Only the edge function may count AI use.
revoke all on function public.li_ai_use(text) from anon;
grant execute on function public.li_ai_use(text) to service_role;
