-- ============================================================================
--  أمان — أكواد تفعيل Pro
--  يتنفّذ مرة واحدة في Supabase → SQL Editor → New query → الصق كله → Run.
--  آمن لو اتشغّل أكتر من مرة.
-- ============================================================================
create extension if not exists pgcrypto;

-- 1) الأكواد
create table if not exists activation_codes (
  code text primary key,
  plan text not null default 'pro',
  status text not null default 'unused' check (status in ('unused', 'redeemed', 'revoked')),
  created_at timestamptz not null default now(),
  redeemed_at timestamptz,
  redeemed_by uuid references auth.users on delete set null,
  redeemed_device text,
  note text
);

-- 2) استحقاق كل مستخدم (منفصل عن جدول العيلة members)
create table if not exists activation_entitlements (
  user_id uuid primary key references auth.users on delete cascade,
  plan text not null,
  code text references activation_codes (code),
  created_at timestamptz not null default now()
);

alter table activation_codes enable row level security;
alter table activation_entitlements enable row level security;
-- مفيش أي سياسة للـ anon: التطبيق بيوصل للدوال بس، ومش بيقدر يقرا الجدول.

-- نسخ قديمة (لو اشتغلت قبل كده)
drop policy if exists admin_read_codes on activation_codes;
drop function if exists admin_generate_codes(int, text, text);
drop function if exists admin_set_passphrase(text);
drop function if exists admin_check(text);

-- 3) مين الأدمن: الإيميل اللي في الـ JWT
create or replace function is_admin() returns boolean
language sql stable as $$
  select coalesce((auth.jwt() ->> 'email') = 'h14626864@gmail.com', false);
$$;

drop policy if exists admin_read_codes on activation_codes;
create policy admin_read_codes on activation_codes
  for select to authenticated using (is_admin());

-- 4) التطبيق: يبعت كود واحد ويرجع صالح/مش صالح. مفيش قايمة بتتسرّب.
create or replace function redeem_code(p_code text, p_device text default null) returns json
language plpgsql security definer set search_path = public as $$
declare r activation_codes; me uuid := auth.uid(); key text := upper(trim(coalesce(p_code, '')));
begin
  if length(key) < 4 then
    return json_build_object('valid', false, 'reason', 'bad_code');
  end if;

  update activation_codes
     set status = 'redeemed', redeemed_at = now(), redeemed_by = me, redeemed_device = p_device
   where code = key and status = 'unused'
  returning * into r;

  if r.code is null then
    select * into r from activation_codes where code = key;
    if r.code is null then
      return json_build_object('valid', false, 'reason', 'unknown');
    end if;
    -- نفس الجهاز بيعيد التفعيل (مسح بيانات أو إعادة تثبيت): نرجّعله حقه بدل ما الكود يتحرق.
    if r.status = 'redeemed' and p_device is not null and r.redeemed_device = p_device then
      if me is not null then
        insert into activation_entitlements (user_id, plan, code) values (me, r.plan, r.code)
        on conflict (user_id) do update set plan = excluded.plan, code = excluded.code, created_at = now();
      end if;
      return json_build_object('valid', true, 'plan', r.plan, 'again', true);
    end if;
    return json_build_object('valid', false, 'reason', r.status);
  end if;

  if me is not null then
    insert into activation_entitlements (user_id, plan, code) values (me, r.plan, r.code)
    on conflict (user_id) do update set plan = excluded.plan, code = excluded.code, created_at = now();
  end if;

  return json_build_object('valid', true, 'plan', r.plan);
end $$;
grant execute on function redeem_code(text, text) to anon, authenticated;

-- 5) التطبيق بعد إعادة التثبيت: خطة المستخدم الحالي أو null
create or replace function my_plan() returns text
language sql stable security definer set search_path = public as $$
  select plan from activation_entitlements where user_id = auth.uid();
$$;
grant execute on function my_plan() to authenticated;

-- 6) الأدمن: توليد أكواد
create or replace function admin_generate_codes(p_count int, p_plan text default 'pro', p_note text default null)
returns setof text
language plpgsql security definer set search_path = public, extensions as $$
declare i int; c text;
begin
  if not is_admin() then
    raise exception 'not allowed';
  end if;
  for i in 1 .. least(greatest(p_count, 1), 200) loop
    c := 'AMAN-' || upper(substr(encode(gen_random_bytes(8), 'hex'), 1, 4))
              || '-' || upper(substr(encode(gen_random_bytes(8), 'hex'), 1, 4))
              || '-' || upper(substr(encode(gen_random_bytes(8), 'hex'), 1, 4));
    insert into activation_codes (code, plan, note) values (c, p_plan, p_note);
    return next c;
  end loop;
end $$;
grant execute on function admin_generate_codes(int, text, text) to authenticated;

-- 7) الأدمن: إلغاء كود
create or replace function admin_revoke_code(p_code text) returns boolean
language plpgsql security definer set search_path = public as $$
begin
  if not is_admin() then
    raise exception 'not allowed';
  end if;
  update activation_codes set status = 'revoked' where code = upper(trim(p_code)) and status = 'unused';
  return found;
end $$;
grant execute on function admin_revoke_code(text) to authenticated;
