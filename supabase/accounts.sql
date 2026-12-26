-- ============================================================================
--  أمان — حسابات بالاسم ورقم الموبايل (بدون إيميل وبدون باسورد)
--  يتنفّذ مرة واحدة في SQL Editor. آمن لو اتشغّل أكتر من مرة.
-- ============================================================================
create extension if not exists pgcrypto;

create table if not exists accounts (
  id uuid primary key default gen_random_uuid(),
  name text not null,
  name_key text generated always as (lower(regexp_replace(trim(name), '\s+', ' ', 'g'))) stored,
  phone text not null unique,
  dob date,
  plan text,
  plan_code text,
  password_hash text,
  created_at timestamptz not null default now(),
  last_seen timestamptz
);

create table if not exists account_sessions (
  token_hash text primary key,
  account_id uuid not null references accounts(id) on delete cascade,
  created_at timestamptz not null default now(),
  expires_at timestamptz not null
);
create index if not exists account_sessions_account on account_sessions(account_id);

alter table accounts enable row level security;
alter table account_sessions enable row level security;
revoke all on accounts from anon, authenticated;
revoke all on account_sessions from anon, authenticated;

alter table activation_codes add column if not exists redeemed_account uuid references accounts(id) on delete set null;

create or replace function aman_phone(p text) returns text
language sql immutable as $$
  select regexp_replace(coalesce(p, ''), '[^0-9]', '', 'g');
$$;

create or replace function aman_new_session(p_account uuid) returns text
language plpgsql security definer set search_path = public, extensions as $$
declare t text := encode(gen_random_bytes(32), 'hex');
begin
  insert into account_sessions(token_hash, account_id, expires_at)
  values (encode(digest(t, 'sha256'), 'hex'), p_account, now() + interval '180 days');
  return t;
end $$;

create or replace function aman_who(p_token text) returns uuid
language plpgsql security definer set search_path = public, extensions as $$
declare a uuid;
begin
  select account_id into a from account_sessions
   where token_hash = encode(digest(coalesce(p_token, ''), 'sha256'), 'hex') and expires_at > now();
  return a;
end $$;

create or replace function sign_up(p_name text, p_phone text, p_dob date) returns json
language plpgsql security definer set search_path = public, extensions as $$
declare ph text := aman_phone(p_phone);
        nm text := trim(regexp_replace(coalesce(p_name, ''), '\s+', ' ', 'g'));
        a accounts; t text;
begin
  if length(nm) < 2 then return json_build_object('ok', false, 'reason', 'name_short'); end if;
  if length(ph) < 8 or length(ph) > 15 then return json_build_object('ok', false, 'reason', 'phone_bad'); end if;
  if p_dob is null or p_dob < date '1900-01-01' or p_dob > (current_date - interval '8 years')
    then return json_build_object('ok', false, 'reason', 'dob_bad'); end if;
  if exists (select 1 from accounts where phone = ph) then
    return json_build_object('ok', false, 'reason', 'phone_taken');
  end if;
  insert into accounts(name, phone, dob) values (nm, ph, p_dob) returning * into a;
  t := aman_new_session(a.id);
  return json_build_object('ok', true, 'token', t, 'name', a.name, 'phone', a.phone,
                           'dob', a.dob, 'plan', a.plan);
exception when unique_violation then
  return json_build_object('ok', false, 'reason', 'phone_taken');
end $$;

create or replace function sign_in(p_name text, p_phone text) returns json
language plpgsql security definer set search_path = public, extensions as $$
declare ph text := aman_phone(p_phone);
        nm text := lower(trim(regexp_replace(coalesce(p_name, ''), '\s+', ' ', 'g')));
        a accounts; t text; tries int;
begin
  if length(ph) < 8 or length(ph) > 15 then return json_build_object('ok', false, 'reason', 'phone_bad'); end if;
  select * into a from accounts where phone = ph;
  if a.id is null then return json_build_object('ok', false, 'reason', 'no_account'); end if;
  select count(*) into tries from account_sessions
   where account_id = a.id and created_at > now() - interval '10 minutes';
  if tries >= 10 then return json_build_object('ok', false, 'reason', 'too_many'); end if;
  if a.name_key <> nm then return json_build_object('ok', false, 'reason', 'name_mismatch'); end if;
  update accounts set last_seen = now() where id = a.id;
  t := aman_new_session(a.id);
  return json_build_object('ok', true, 'token', t, 'name', a.name, 'phone', a.phone,
                           'dob', a.dob, 'plan', a.plan);
end $$;

create or replace function my_account(p_token text) returns json
language plpgsql security definer set search_path = public, extensions as $$
declare a accounts;
begin
  select ac.* into a from accounts ac
    join account_sessions s on s.account_id = ac.id
   where s.token_hash = encode(digest(coalesce(p_token, ''), 'sha256'), 'hex')
     and s.expires_at > now();
  if a.id is null then return json_build_object('ok', false, 'reason', 'signed_out'); end if;
  update accounts set last_seen = now() where id = a.id;
  return json_build_object('ok', true, 'name', a.name, 'phone', a.phone, 'dob', a.dob, 'plan', a.plan);
end $$;

create or replace function sign_out(p_token text) returns json
language plpgsql security definer set search_path = public, extensions as $$
begin
  delete from account_sessions
   where token_hash = encode(digest(coalesce(p_token, ''), 'sha256'), 'hex');
  return json_build_object('ok', true);
end $$;

drop function if exists redeem_code(text, text);
create or replace function redeem_code(p_token text, p_code text, p_device text default null) returns json
language plpgsql security definer set search_path = public, extensions as $$
declare a uuid := aman_who(p_token);
        r activation_codes; key text := upper(trim(coalesce(p_code, '')));
begin
  if a is null then return json_build_object('valid', false, 'reason', 'signed_out'); end if;
  if length(key) < 4 then return json_build_object('valid', false, 'reason', 'bad_code'); end if;

  update activation_codes
     set status = 'redeemed', redeemed_at = now(), redeemed_account = a, redeemed_device = p_device
   where code = key and status = 'unused'
  returning * into r;

  if r.code is null then
    select * into r from activation_codes where code = key;
    if r.code is null then return json_build_object('valid', false, 'reason', 'unknown'); end if;
    if r.status = 'redeemed'
       and (r.redeemed_account = a or (p_device is not null and r.redeemed_device = p_device)) then
      update accounts set plan = r.plan, plan_code = r.code where id = a;
      return json_build_object('valid', true, 'plan', r.plan, 'again', true);
    end if;
    return json_build_object('valid', false, 'reason', r.status);
  end if;

  update accounts set plan = r.plan, plan_code = r.code where id = a;
  return json_build_object('valid', true, 'plan', r.plan);
end $$;

drop function if exists my_plan();
create or replace function my_plan(p_token text) returns text
language sql security definer set search_path = public, extensions as $$
  select ac.plan from accounts ac
    join account_sessions s on s.account_id = ac.id
   where s.token_hash = encode(digest(coalesce(p_token, ''), 'sha256'), 'hex')
     and s.expires_at > now();
$$;

grant execute on function sign_up(text, text, date) to anon, authenticated;
grant execute on function sign_in(text, text) to anon, authenticated;
grant execute on function my_account(text) to anon, authenticated;
grant execute on function sign_out(text) to anon, authenticated;
grant execute on function redeem_code(text, text, text) to anon, authenticated;
grant execute on function my_plan(text) to anon, authenticated;
