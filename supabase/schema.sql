-- Standr-account: tabellen, RLS, triggers, bescherming tegen nepaccounts en account verwijderen.
-- Toegepast door de workflow Backend (Management API, database/query). Idempotent: kan elke keer opnieuw draaien.
-- Contract voor apps en website: docs/account-sync.md.

create extension if not exists pgcrypto with schema extensions;

-- ---------------------------------------------------------------------------------------------------------------
-- Geheimen op de server (zout voor de netwerk-hash). Nooit leesbaar voor apps of website.
create table if not exists public.standr_secret (
  id int primary key default 1 check (id = 1),
  signup_salt text not null
);
alter table public.standr_secret enable row level security;
revoke all on public.standr_secret from anon, authenticated;
insert into public.standr_secret (id, signup_salt)
values (1, encode(extensions.gen_random_bytes(16), 'hex'))
on conflict (id) do nothing;

-- ---------------------------------------------------------------------------------------------------------------
-- updated_at zet de server altijd zelf (de waarde van de client telt niet).
create or replace function public.standr_touch() returns trigger
language plpgsql as $$
begin
  new.updated_at := now();
  return new;
end $$;

-- ---------------------------------------------------------------------------------------------------------------
-- Gegevens

create table if not exists public.standr_homes (
  user_id uuid primary key default auth.uid() references auth.users(id) on delete cascade,
  postcode text not null default '',
  house_number text not null default '',
  street text not null default '',
  city text not null default '',
  province text not null default '',
  grid_operator text not null default '',
  water_company text not null default '',
  heat_supplier text not null default '',
  updated_at timestamptz not null default now()
);

create table if not exists public.standr_utility_setups (
  user_id uuid not null default auth.uid() references auth.users(id) on delete cascade,
  utility text not null check (utility in ('stroom', 'gas', 'water', 'warmte')),
  is_active boolean not null default false,
  supplier_id uuid,
  input_mode text not null default 'stand' check (input_mode in ('stand', 'verbruik', 'automatisch')),
  billing_mode text not null default 'voorschot' check (billing_mode in ('voorschot', 'werkelijk')),
  billing_mode_chosen boolean not null default false,
  advance_amount double precision not null default 0,
  advances_per_year int not null default 12 check (advances_per_year between 1 and 12),
  settlement_month int not null default 0 check (settlement_month between 0 and 12),
  combined_with_gas boolean not null default false,
  updated_at timestamptz not null default now(),
  primary key (user_id, utility)
);

create table if not exists public.standr_suppliers (
  id uuid primary key,
  user_id uuid not null default auth.uid() references auth.users(id) on delete cascade,
  name text not null default '' check (length(name) <= 80),
  utility text not null check (utility in ('stroom', 'gas', 'water', 'warmte')),
  year int not null default 2026 check (year between 2000 and 2100),
  is_custom boolean not null default false,
  is_dynamic boolean not null default false,
  unit_price double precision not null default 0,
  dynamic_markup double precision not null default 0,
  energy_tax_per_unit double precision not null default 0,
  extra_tax_per_unit double precision not null default 0,
  fixed_per_year double precision not null default 0,
  grid_per_year double precision not null default 0,
  meter_per_year double precision not null default 0,
  rent_per_year double precision not null default 0,
  reduction_per_year double precision not null default 0,
  note text not null default '' check (length(note) <= 500),
  deleted boolean not null default false,
  updated_at timestamptz not null default now()
);

create table if not exists public.standr_readings (
  id uuid primary key,
  user_id uuid not null default auth.uid() references auth.users(id) on delete cascade,
  utility text not null check (utility in ('stroom', 'gas', 'water', 'warmte')),
  kind text not null default 'stand' check (kind in ('stand', 'verbruik', 'automatisch')),
  date timestamptz not null,
  period_start timestamptz,
  value double precision not null default 0,
  is_new_meter boolean not null default false,
  note text not null default '' check (length(note) <= 500),
  cost double precision,
  created_at timestamptz not null default now(),
  deleted boolean not null default false,
  updated_at timestamptz not null default now()
);

create table if not exists public.standr_one_off_costs (
  id uuid primary key,
  user_id uuid not null default auth.uid() references auth.users(id) on delete cascade,
  name text not null default '' check (length(name) <= 120),
  utility text not null check (utility in ('stroom', 'gas', 'water', 'warmte')),
  amount double precision not null default 0,
  date timestamptz not null,
  deleted boolean not null default false,
  updated_at timestamptz not null default now()
);

-- Indexen voor de pull (updated_at) per gebruiker
create index if not exists standr_suppliers_pull on public.standr_suppliers (user_id, updated_at);
create index if not exists standr_readings_pull on public.standr_readings (user_id, updated_at);
create index if not exists standr_readings_util on public.standr_readings (user_id, utility, date);
create index if not exists standr_one_off_pull on public.standr_one_off_costs (user_id, updated_at);
create index if not exists standr_setups_pull on public.standr_utility_setups (user_id, updated_at);

-- Triggers, RLS en rechten per tabel
do $$
declare t text;
begin
  foreach t in array array['standr_homes', 'standr_utility_setups', 'standr_suppliers', 'standr_readings', 'standr_one_off_costs'] loop
    execute format('drop trigger if exists %I_touch on public.%I', t, t);
    execute format('create trigger %I_touch before insert or update on public.%I for each row execute function public.standr_touch()', t, t);
    execute format('alter table public.%I enable row level security', t);
    execute format('drop policy if exists %I_owner on public.%I', t, t);
    execute format('create policy %I_owner on public.%I for all to authenticated using (user_id = auth.uid()) with check (user_id = auth.uid())', t, t);
    execute format('revoke all on public.%I from anon', t);
    execute format('grant select, insert, update on public.%I to authenticated', t);
  end loop;
end $$;

-- Een gebruiker mag een rij niet "overnemen" door een bestaand id van een ander te upserten: user_id is niet te wijzigen.
create or replace function public.standr_keep_owner() returns trigger
language plpgsql as $$
begin
  if new.user_id is distinct from old.user_id then
    raise exception 'user_id cannot change' using errcode = '42501';
  end if;
  return new;
end $$;
do $$
declare t text;
begin
  foreach t in array array['standr_homes', 'standr_utility_setups', 'standr_suppliers', 'standr_readings', 'standr_one_off_costs'] loop
    execute format('drop trigger if exists %I_owner_fixed on public.%I', t, t);
    execute format('create trigger %I_owner_fixed before update on public.%I for each row execute function public.standr_keep_owner()', t, t);
  end loop;
end $$;

-- ---------------------------------------------------------------------------------------------------------------
-- Account verwijderen: alle gegevens (cascade) en het account zelf. Lokale gegevens op de toestellen blijven.
create or replace function public.standr_delete_account() returns jsonb
language plpgsql security definer set search_path = public, auth as $$
declare uid uuid := auth.uid();
begin
  if uid is null then raise exception 'not signed in' using errcode = '28000'; end if;
  delete from auth.users where id = uid;
  return jsonb_build_object('ok', true);
end $$;
revoke all on function public.standr_delete_account() from public, anon;
grant execute on function public.standr_delete_account() to authenticated;

-- ---------------------------------------------------------------------------------------------------------------
-- Bescherming tegen nepaccounts (Auth-hook "Before User Created", aangezet door de workflow Backend), zoals bij Pasr:
-- 1. honeypot: user_metadata.hp niet leeg (verborgen veld op de website, het veld "website" in de apps);
-- 2. te veel: meer dan 3 accounts per uur of 10 per dag vanaf één netwerk;
-- 3. wegwerp-e-mail: domein in standr_disposable_domains.
-- Geen tijdmeting: wie snel is (wachtwoordmanager) is geen bot. Er wordt geen IP- of e-mailadres bewaard: alleen een
-- gezouten hash van het netwerk, 7 dagen.
create table if not exists public.standr_signup_attempts (
  id bigint generated always as identity primary key,
  ip_hash text not null,
  at timestamptz not null default now(),
  allowed boolean not null,
  reason text
);
create index if not exists standr_signup_attempts_ip on public.standr_signup_attempts (ip_hash, at);
alter table public.standr_signup_attempts enable row level security;
revoke all on public.standr_signup_attempts from anon, authenticated;

create table if not exists public.standr_disposable_domains (domain text primary key);
alter table public.standr_disposable_domains enable row level security;
revoke all on public.standr_disposable_domains from anon, authenticated;
insert into public.standr_disposable_domains (domain) values
  ('mailinator.com'), ('guerrillamail.com'), ('10minutemail.com'), ('tempmail.com'), ('temp-mail.org'),
  ('yopmail.com'), ('trashmail.com'), ('getnada.com'), ('dispostable.com'), ('sharklasers.com'),
  ('maildrop.cc'), ('throwawaymail.com'), ('fakeinbox.com'), ('mohmal.com'), ('emailondeck.com'),
  ('tempmail.plus'), ('minutemail.com'), ('mailnesia.com'), ('spamgourmet.com'), ('burnermail.io')
on conflict do nothing;

create or replace function public.standr_before_user_created(event jsonb) returns jsonb
language plpgsql security definer set search_path = public, extensions as $$
declare
  u jsonb := case when jsonb_typeof(event->'user') = 'object' then event->'user' else '{}'::jsonb end;
  meta jsonb := u->'user_metadata';
  ip text := nullif(btrim(coalesce(event->'metadata'->>'ip_address', '')), '');
  net text; h text; reason text; dom text;
begin
  if coalesce(u->'app_metadata'->>'provider', 'email') <> 'email' then return '{}'::jsonb; end if;
  begin
    dom := lower(substring(coalesce(u->>'email', '') from '@([^@]*)$'));
    if jsonb_typeof(meta) = 'object' and coalesce(btrim(meta->>'hp'), '') <> '' then
      reason := 'honeypot';
    elsif dom is not null and exists (select 1 from public.standr_disposable_domains d
                                      where dom = d.domain or dom like '%.' || d.domain) then
      reason := 'disposable';
    end if;
    if ip is not null then
      -- IPv6: het /64-netwerk; IPv4: het adres
      net := case when position(':' in ip) > 0 then set_masklen(ip::inet, 64)::cidr::text else host(ip::inet) end;
      select encode(digest(signup_salt || '|' || net, 'sha256'), 'hex') into h from public.standr_secret where id = 1;
      perform pg_advisory_xact_lock(hashtextextended('standr_signup:' || h, 0));
      if reason is null and (
           (select count(*) from public.standr_signup_attempts where ip_hash = h and allowed and at > now() - interval '1 hour') >= 3
        or (select count(*) from public.standr_signup_attempts where ip_hash = h and allowed and at > now() - interval '24 hours') >= 10) then
        reason := 'rate_limit';
      end if;
      insert into public.standr_signup_attempts (ip_hash, allowed, reason) values (h, reason is null, reason);
      delete from public.standr_signup_attempts where at < now() - interval '7 days';
    end if;
  exception when others then
    raise warning 'standr_before_user_created: % (%)', sqlerrm, sqlstate;
    return '{}'::jsonb;   -- een fout in de controle blokkeert nooit een echte aanmelding
  end;
  if reason = 'rate_limit' then
    return jsonb_build_object('error', jsonb_build_object('http_code', 429, 'message', 'Too many sign-ups from this network. Try again later.'));
  elsif reason = 'disposable' then
    return jsonb_build_object('error', jsonb_build_object('http_code', 400, 'message', 'Use a permanent email address.'));
  elsif reason is not null then
    return jsonb_build_object('error', jsonb_build_object('http_code', 400, 'message', 'Something went wrong. Please try again.'));
  end if;
  return '{}'::jsonb;
end $$;
revoke all on function public.standr_before_user_created(jsonb) from public, anon, authenticated;
grant execute on function public.standr_before_user_created(jsonb) to supabase_auth_admin;
grant usage on schema public to supabase_auth_admin;
grant all on public.standr_signup_attempts, public.standr_disposable_domains, public.standr_secret to supabase_auth_admin;

-- Honeypot nooit in het account bewaren; voornaam opschonen (max. 40 tekens, geen links of HTML); app = ios|android|web.
create or replace function public.standr_user_meta() returns trigger
language plpgsql security definer set search_path = public as $$
declare v text;
begin
  if new.raw_user_meta_data is null or jsonb_typeof(new.raw_user_meta_data) <> 'object' then return new; end if;
  new.raw_user_meta_data := new.raw_user_meta_data - 'hp' - 'fill_ms';
  if new.raw_user_meta_data ? 'app' and coalesce(new.raw_user_meta_data->>'app', '') not in ('ios', 'android', 'web') then
    new.raw_user_meta_data := new.raw_user_meta_data - 'app';
  end if;
  v := new.raw_user_meta_data->>'first_name';
  if v is not null then
    v := left(btrim(regexp_replace(regexp_replace(v, '[<>]', '', 'g'), '\s+', ' ', 'g')), 40);
    if v ~* '(://|www\.|@)' or v = '' then
      new.raw_user_meta_data := new.raw_user_meta_data - 'first_name';
    else
      new.raw_user_meta_data := jsonb_set(new.raw_user_meta_data, '{first_name}', to_jsonb(v));
    end if;
  end if;
  return new;
end $$;
revoke all on function public.standr_user_meta() from public, anon, authenticated;
drop trigger if exists standr_user_meta on auth.users;
create trigger standr_user_meta before insert or update of raw_user_meta_data on auth.users
  for each row execute function public.standr_user_meta();

-- ---------------------------------------------------------------------------------------------------------------
-- Opruimen (pg_cron, elk uur, als pg_cron beschikbaar is): onbevestigde accounts zonder gegevens na 48 uur weg,
-- tombstones na 180 dagen.
create or replace function public.standr_cleanup() returns int
language plpgsql security definer set search_path = public, auth as $$
declare n int;
begin
  delete from auth.users x
  where x.email_confirmed_at is null and x.created_at < now() - interval '48 hours' and x.last_sign_in_at is null
    and not exists (select 1 from public.standr_readings r where r.user_id = x.id);
  get diagnostics n = row_count;
  delete from public.standr_readings where deleted and updated_at < now() - interval '180 days';
  delete from public.standr_suppliers where deleted and updated_at < now() - interval '180 days';
  delete from public.standr_one_off_costs where deleted and updated_at < now() - interval '180 days';
  return n;
end $$;
revoke all on function public.standr_cleanup() from public, anon, authenticated;
do $$
begin
  create extension if not exists pg_cron;
  if exists (select 1 from cron.job where jobname = 'standr_cleanup') then
    perform cron.unschedule('standr_cleanup');
  end if;
  perform cron.schedule('standr_cleanup', '17 * * * *', 'select public.standr_cleanup()');
exception when others then
  raise notice 'pg_cron niet beschikbaar: %', sqlerrm;
end $$;

-- Kleine telling voor het beheer later (aantal accounts), alleen voor de service role.
create or replace function public.standr_account_stats() returns jsonb
language sql security definer set search_path = public, auth as $$
  select jsonb_build_object(
    'accounts', (select count(*) from auth.users),
    'confirmed', (select count(*) from auth.users where email_confirmed_at is not null),
    'with_data', (select count(distinct user_id) from public.standr_readings)
  );
$$;
revoke all on function public.standr_account_stats() from public, anon, authenticated;

-- ---------------------------------------------------------------------------------------------------------------
-- Tarievencatalogus (openbaar): ingebouwde leveranciers en tarieven per jaar. Apps en website halen hem op;
-- alleen de service role (beheer) schrijft. Contract: docs/tariff-catalog.md. Seed: supabase/catalog-seed.sql.
create table if not exists public.standr_catalog (
  id text primary key,
  utility text not null check (utility in ('stroom', 'gas', 'water', 'warmte')),
  name text not null,
  year int not null check (year between 2020 and 2100),
  is_dynamic boolean not null default false,
  supports_tibber boolean not null default false,
  unit_price numeric not null default 0 check (unit_price >= 0),
  dynamic_markup numeric not null default 0 check (dynamic_markup >= 0),
  energy_tax_per_unit numeric not null default 0 check (energy_tax_per_unit >= 0),
  extra_tax_per_unit numeric not null default 0 check (extra_tax_per_unit >= 0),
  fixed_per_year numeric not null default 0 check (fixed_per_year >= 0),
  grid_per_year numeric not null default 0 check (grid_per_year >= 0),
  meter_per_year numeric not null default 0 check (meter_per_year >= 0),
  rent_per_year numeric not null default 0 check (rent_per_year >= 0),
  reduction_per_year numeric not null default 0 check (reduction_per_year >= 0),
  note text not null default '',
  sort int not null default 0,
  active boolean not null default true,
  updated_at timestamptz not null default now(),
  unique (utility, name, year)
);
alter table public.standr_catalog enable row level security;
drop policy if exists standr_catalog_read on public.standr_catalog;
create policy standr_catalog_read on public.standr_catalog for select to anon, authenticated using (active);
revoke insert, update, delete, truncate on public.standr_catalog from anon, authenticated;
grant select on public.standr_catalog to anon, authenticated;

create table if not exists public.standr_catalog_meta (
  key text primary key,
  value jsonb not null default '{}'::jsonb,
  updated_at timestamptz not null default now()
);
alter table public.standr_catalog_meta enable row level security;
drop policy if exists standr_catalog_meta_read on public.standr_catalog_meta;
create policy standr_catalog_meta_read on public.standr_catalog_meta for select to anon, authenticated using (true);
revoke insert, update, delete, truncate on public.standr_catalog_meta from anon, authenticated;
grant select on public.standr_catalog_meta to anon, authenticated;

create or replace function public.standr_catalog_touch() returns trigger
language plpgsql set search_path = public as $$
begin
  new.updated_at := now();
  return new;
end $$;
drop trigger if exists standr_catalog_touch on public.standr_catalog;
create trigger standr_catalog_touch before insert or update on public.standr_catalog
  for each row execute function public.standr_catalog_touch();

-- Na elke wijziging: versie +1 en de jaren per voorziening opnieuw uitrekenen.
create or replace function public.standr_catalog_bump() returns trigger
language plpgsql security definer set search_path = public as $$
declare v int; y jsonb;
begin
  select coalesce((value->>'version')::int, 0) + 1 into v from public.standr_catalog_meta where key = 'catalog';
  v := coalesce(v, 1);
  select coalesce(jsonb_object_agg(utility, years), '{}'::jsonb) into y
  from (select utility, jsonb_agg(distinct year order by year) as years from public.standr_catalog where active group by utility) t;
  insert into public.standr_catalog_meta (key, value, updated_at)
  values ('catalog', jsonb_build_object('version', v, 'years', y), now())
  on conflict (key) do update set value = excluded.value, updated_at = now();
  return null;
end $$;
revoke all on function public.standr_catalog_bump() from public, anon, authenticated;
drop trigger if exists standr_catalog_bump on public.standr_catalog;
create trigger standr_catalog_bump after insert or update or delete on public.standr_catalog
  for each statement execute function public.standr_catalog_bump();

-- Service role (alleen server: beheer via lrbeheer, workflows) mag alles in public.
-- Nieuwe Supabase-projecten geven tabellen niet meer vanzelf aan service_role; zonder dit gaven de tabs
-- Tarieven en Accounts in het beheer "permission denied" (HTTP 500).
grant usage on schema public to service_role;
grant all on all tables in schema public to service_role;
grant all on all sequences in schema public to service_role;
grant execute on all functions in schema public to service_role;
alter default privileges in schema public grant all on tables to service_role;
alter default privileges in schema public grant all on sequences to service_role;
alter default privileges in schema public grant execute on functions to service_role;
