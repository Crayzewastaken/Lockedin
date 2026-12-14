-- Locked In Pro licence server. Same model as the Video Replay PHP licence server:
--   1. The buyer pays with a Stripe Payment Link. The app adds ?client_reference_id=<phone id>.
--   2. Stripe calls the li-license edge function (/stripe). It checks Stripe's signature and
--      calls li_stripe_paid, which makes a key and links it to the phone (license_pending).
--   3. The app calls /check (by phone) or /validate (by key). The edge function answers with a
--      licence token signed with Ed25519. The app checks it with the public key built into it.
--   4. Renewals, cancels and refunds move the end date or revoke the key.
-- Keys from before this file (make_key, li_trial, build 55 apps) keep working.
-- Every li_lic_* / li_stripe_* function is for the edge function only (service_role).

alter table lockedin.licenses
  add column if not exists plan text,   -- monthly | yearly | lifetime | manual | trial
  add column if not exists status text not null default 'active',
  add column if not exists key text,    -- paid keys only, so "email me my key" can resend them
  add column if not exists email text,
  add column if not exists stripe_customer text,
  add column if not exists stripe_subscription text,
  add column if not exists stripe_session text,
  add column if not exists stripe_payment text;

do $$ begin
  alter table lockedin.licenses add constraint licenses_status_chk check (status in ('active', 'revoked'));
exception when duplicate_object then null; end $$;
create unique index if not exists licenses_stripe_session on lockedin.licenses (stripe_session);
create index if not exists licenses_stripe_sub on lockedin.licenses (stripe_subscription);
create index if not exists licenses_email on lockedin.licenses (email);
update lockedin.licenses set plan = case when kind = 'trial' then 'trial' else 'manual' end where plan is null;

-- Phones that use a key. A key works on up to 3 phones seen in the last 60 days.
create table if not exists lockedin.license_devices (
  license_id  bigint not null references lockedin.licenses(id) on delete cascade,
  device_hash text not null,
  first_seen  timestamptz not null default now(),
  last_seen   timestamptz not null default now(),
  primary key (license_id, device_hash)
);

-- A paid key waiting for the phone that bought it (like vr-pending). Kept 30 days.
create table if not exists lockedin.license_pending (
  device_hash text not null,
  license_id  bigint not null references lockedin.licenses(id) on delete cascade,
  created_at  timestamptz not null default now(),
  primary key (device_hash, license_id)
);

create table if not exists lockedin.license_log (
  id     bigint generated always as identity primary key,
  at     timestamptz not null default now(),
  event  text not null,
  detail text
);

-- What the app shows on the Pro screen. Change prices and links here, no app update needed.
create table if not exists lockedin.shop (
  plan   text primary key check (plan in ('monthly', 'yearly', 'lifetime')),
  label  text not null,
  price  text not null,
  note   text,
  url    text not null,
  sort   int  not null default 0,
  active boolean not null default true
);

create table if not exists lockedin.recover_rate (
  email_hash text primary key,
  at         timestamptz not null
);

alter table lockedin.license_devices enable row level security;
alter table lockedin.license_pending enable row level security;
alter table lockedin.license_log enable row level security;
alter table lockedin.shop enable row level security;
alter table lockedin.recover_rate enable row level security;

create or replace function lockedin.dev_hash(p_device text) returns text
language sql immutable set search_path = '' as $$
  select encode(extensions.digest(coalesce(p_device, ''), 'sha256'), 'hex')
$$;

create or replace function lockedin.log(p_event text, p_detail text) returns void
language sql volatile set search_path = '' as $$
  insert into lockedin.license_log (event, detail) values (p_event, left(p_detail, 500));
  delete from lockedin.license_log where at < now() - interval '180 days';
$$;

-- A valid, active, unexpired licence, or an error.
create or replace function lockedin.license(p_key text) returns lockedin.licenses
language plpgsql stable security definer set search_path = '' as $$
declare l lockedin.licenses;
begin
  select * into l from lockedin.licenses where key_hash = lockedin.key_hash(p_key);
  if l.id is null then raise exception 'That key is not valid'; end if;
  if l.status <> 'active' then raise exception 'This Pro key was cancelled'; end if;
  if l.expires_at is not null and l.expires_at < now() then raise exception 'This Pro key has expired'; end if;
  return l;
end $$;

create or replace function lockedin.make_key(p_kind text default 'pro', p_days int default null, p_note text default null) returns text
language plpgsql volatile set search_path = '' as $$
declare k text := lockedin.new_key();
begin
  insert into lockedin.licenses (key_hash, kind, plan, expires_at, note)
  values (lockedin.key_hash(k), p_kind, case when p_kind = 'trial' then 'trial' else 'manual' end,
          case when p_days is null then null else now() + make_interval(days => p_days) end, p_note);
  return k;
end $$;

-- Owner only (SQL editor): stop a key now.  select lockedin.revoke_key('LI-XXXX-XXXX-XXXX');
create or replace function lockedin.revoke_key(p_key text) returns boolean
language plpgsql volatile set search_path = '' as $$
begin
  update lockedin.licenses set status = 'revoked' where key_hash = lockedin.key_hash(p_key);
  perform lockedin.log('revoke', 'manual');
  return found;
end $$;

create or replace function public.li_trial(p_device text) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare dh text; k text; e timestamptz := now() + interval '7 days';
begin
  if p_device is null or char_length(p_device) < 16 then raise exception 'bad device'; end if;
  dh := lockedin.dev_hash(p_device);
  if exists (select 1 from lockedin.licenses where device_hash = dh) then
    raise exception 'You already used the free trial on this phone';
  end if;
  k := lockedin.new_key();
  insert into lockedin.licenses (key_hash, kind, plan, expires_at, device_hash) values (lockedin.key_hash(k), 'trial', 'trial', e, dh);
  perform lockedin.log('trial', null);
  return jsonb_build_object('key', k, 'kind', 'trial', 'expires_at', e);
end $$;

-- Check a key for one phone and remember the phone.
create or replace function public.li_lic_validate(p_key text, p_device text) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare l lockedin.licenses := lockedin.license(p_key); dh text; n int;
begin
  if p_device is null or p_device !~ '^[0-9a-f]{64}$' then raise exception 'bad device'; end if;
  dh := lockedin.dev_hash(p_device);
  insert into lockedin.license_devices (license_id, device_hash) values (l.id, dh)
  on conflict (license_id, device_hash) do update set last_seen = now();
  select count(*) into n from lockedin.license_devices where license_id = l.id and last_seen > now() - interval '60 days';
  if n > 3 then
    raise exception 'This key is already used on 3 phones. Remove it from one of them first (Pro → Remove key from this phone).';
  end if;
  return jsonb_build_object('id', l.id, 'kind', l.kind, 'plan', l.plan, 'expires_at', l.expires_at);
end $$;

-- "Remove key from this phone": frees one of the 3 places.
create or replace function public.li_lic_release(p_key text, p_device text) returns void
language sql security definer set search_path = '' as $$
  delete from lockedin.license_devices d using lockedin.licenses l
  where d.license_id = l.id and l.key_hash = lockedin.key_hash(p_key) and d.device_hash = lockedin.dev_hash(p_device);
$$;

-- The newest paid, still-good key bought on this phone, or null.
create or replace function public.li_lic_claim(p_device text) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare k text;
begin
  delete from lockedin.license_pending where created_at < now() - interval '30 days';
  select l.key into k from lockedin.license_pending p join lockedin.licenses l on l.id = p.license_id
  where p.device_hash = lockedin.dev_hash(p_device) and l.status = 'active' and l.key is not null
    and (l.expires_at is null or l.expires_at > now())
  order by p.created_at desc limit 1;
  if k is null then return null; end if;
  return jsonb_build_object('key', k);
end $$;

-- Stripe checkout finished and paid. Returns the new key, or duplicate=true for a repeat event.
create or replace function public.li_stripe_paid(p_session text, p_customer text, p_subscription text, p_payment text,
                                                 p_email text, p_plan text, p_device text, p_days int) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare k text := lockedin.new_key(); lid bigint;
begin
  if exists (select 1 from lockedin.licenses where stripe_session = p_session) then
    return jsonb_build_object('duplicate', true);
  end if;
  if p_plan not in ('monthly', 'yearly', 'lifetime') then raise exception 'bad plan %', p_plan; end if;
  insert into lockedin.licenses (key_hash, key, kind, plan, expires_at, email, stripe_customer,
                                 stripe_subscription, stripe_session, stripe_payment)
  values (lockedin.key_hash(k), k, 'pro', p_plan,
          case when p_days is null then null else now() + make_interval(days => p_days) end,
          lower(nullif(trim(p_email), '')), p_customer, p_subscription, p_session, p_payment)
  returning id into lid;
  if p_device ~ '^[0-9a-f]{64}$' then
    insert into lockedin.license_pending (device_hash, license_id) values (lockedin.dev_hash(p_device), lid);
  end if;
  perform lockedin.log('paid', p_plan || ' ' || p_session);
  return jsonb_build_object('key', k, 'id', lid);
end $$;

-- A subscription invoice was paid: Pro runs until p_until.
create or replace function public.li_stripe_renew(p_subscription text, p_until timestamptz) returns boolean
language plpgsql security definer set search_path = '' as $$
begin
  update lockedin.licenses set expires_at = greatest(coalesce(expires_at, p_until), p_until)
  where stripe_subscription = p_subscription and status = 'active';
  perform lockedin.log('renew', p_subscription);
  return found;
end $$;

-- The subscription ended: Pro stops at p_at.
create or replace function public.li_stripe_end(p_subscription text, p_at timestamptz) returns boolean
language plpgsql security definer set search_path = '' as $$
begin
  update lockedin.licenses set expires_at = p_at where stripe_subscription = p_subscription;
  perform lockedin.log('end', p_subscription);
  return found;
end $$;

-- A full refund: stop the key at once.
create or replace function public.li_stripe_refund(p_payment text, p_customer text) returns int
language plpgsql security definer set search_path = '' as $$
declare n int;
begin
  update lockedin.licenses set status = 'revoked' where p_payment is not null and stripe_payment = p_payment;
  get diagnostics n = row_count;
  if n = 0 and p_customer is not null then
    update lockedin.licenses set status = 'revoked' where stripe_customer = p_customer and stripe_subscription is not null;
    get diagnostics n = row_count;
  end if;
  perform lockedin.log('refund', coalesce(p_payment, p_customer));
  return n;
end $$;

-- "Email me my key": paid keys for this email. At most one email per address every 10 minutes.
create or replace function public.li_lic_recover(p_email text) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare e text := lower(trim(coalesce(p_email, ''))); eh text; keys jsonb;
begin
  if e !~ '^[^@\s]+@[^@\s]+\.[^@\s]+$' then raise exception 'Type a valid email'; end if;
  eh := encode(extensions.digest(e, 'sha256'), 'hex');
  if exists (select 1 from lockedin.recover_rate where email_hash = eh and at > now() - interval '10 minutes') then
    return jsonb_build_object('keys', '[]'::jsonb, 'limited', true);
  end if;
  insert into lockedin.recover_rate (email_hash, at) values (eh, now())
  on conflict (email_hash) do update set at = now();
  select coalesce(jsonb_agg(jsonb_build_object('key', key, 'plan', plan, 'expires_at', expires_at) order by id desc), '[]'::jsonb)
  into keys from lockedin.licenses
  where email = e and status = 'active' and key is not null and (expires_at is null or expires_at > now());
  return jsonb_build_object('keys', keys);
end $$;

create or replace function public.li_shop() returns jsonb
language sql stable security definer set search_path = '' as $$
  select coalesce(jsonb_agg(jsonb_build_object('plan', plan, 'label', label, 'price', price, 'note', note, 'url', url) order by sort), '[]'::jsonb)
  from lockedin.shop where active
$$;

do $$
declare f text;
begin
  foreach f in array array[
    'li_lic_validate(text,text)', 'li_lic_release(text,text)', 'li_lic_claim(text)',
    'li_stripe_paid(text,text,text,text,text,text,text,int)', 'li_stripe_renew(text,timestamptz)',
    'li_stripe_end(text,timestamptz)', 'li_stripe_refund(text,text)', 'li_lic_recover(text)', 'li_shop()'
  ] loop
    execute format('revoke all on function public.%s from public, anon, authenticated', f);
    execute format('grant execute on function public.%s to service_role', f);
  end loop;
end $$;

-- Server secrets (signing key, Stripe webhook secret, Resend key) live in Supabase Vault
-- with names that start with "lockedin_". Only the edge function (service_role) can read them.
create or replace function public.li_lic_secrets() returns jsonb
language sql stable security definer set search_path = '' as $$
  select coalesce(jsonb_object_agg(name, decrypted_secret), '{}'::jsonb)
  from vault.decrypted_secrets where name like 'lockedin\_%'
$$;
revoke all on function public.li_lic_secrets() from public, anon, authenticated;
grant execute on function public.li_lic_secrets() to service_role;
