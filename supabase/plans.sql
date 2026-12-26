-- شغّله مرة واحدة بعد schema.sql ثم activation_codes.sql ثم accounts.sql.
create table if not exists aman_members (id uuid primary key references accounts on delete cascade, name text default '', fcm text, code text unique, last_alert timestamptz);
create table if not exists aman_links (a uuid references aman_members on delete cascade, b uuid references aman_members on delete cascade, primary key (a, b));
create table if not exists aman_reports (number text check (number ~ '^[0-9]{5,15}$'), account uuid references accounts on delete cascade, created_at timestamptz default now(), primary key (number, account));
alter table aman_members enable row level security;
alter table aman_links enable row level security;
alter table aman_reports enable row level security;

create or replace view number_stats as
  select number, sum(c)::int as reports, bool_or(v) as verified, max(at) as at from (
    select number, 1 as c, false as v, created_at as at from reports
    union all select number, 1, false, created_at from aman_reports
    union all select number, 0, true, created_at from verified_numbers) x
  group by number;
revoke all on number_stats from anon, authenticated;

create or replace function aman_family_limit(p uuid) returns int language sql stable security definer set search_path = public as $$
  select case (select plan from accounts where id = p) when 'basic' then 2 when 'family' then 5 when 'max' then 20 when 'pro' then 20 else 1 end
$$;

create or replace function family_v2(p_token text, p_action text, p_name text default null, p_fcm text default null, p_code text default null, p_other uuid default null) returns jsonb
language plpgsql security definer set search_path = public, extensions as $$
declare me uuid := aman_who(p_token); other uuid;
begin
  if me is null then raise exception 'سجّل الأول'; end if;
  insert into aman_members (id, name, code) values (me, (select name from accounts where id = me), upper(encode(gen_random_bytes(4), 'hex'))) on conflict (id) do nothing;
  if p_action = 'register' then
    update aman_members set name = coalesce(left(p_name, 40), name), fcm = coalesce(p_fcm, fcm) where id = me;
  elsif p_action = 'link' then
    select id into other from aman_members where code = upper(trim(p_code)) and id <> me;
    if other is null then raise exception 'الكود غلط'; end if;
    perform 1 from aman_members where id in (me, other) order by id for update;
    if not exists (select 1 from aman_links where a = me and b = other) then
      if (select count(*) from aman_links where a = me) >= aman_family_limit(me) then raise exception 'وصلت لحد باقتك'; end if;
      if (select count(*) from aman_links where a = other) >= aman_family_limit(other) then raise exception 'الشخص التاني وصل لحد باقته'; end if;
      insert into aman_links values (me, other), (other, me);
    end if;
  elsif p_action = 'unlink' then
    delete from aman_links where (a = me and b = p_other) or (a = p_other and b = me);
  end if;
  return (select jsonb_build_object('code', m.code, 'name', m.name, 'family',
    coalesce((select jsonb_agg(jsonb_build_object('id', f.id, 'name', f.name)) from aman_links l join aman_members f on f.id = l.b where l.a = me), '[]'::jsonb))
    from aman_members m where m.id = me);
end $$;

drop function if exists report_number(text);
create or replace function report_number(p_token text, p_number text) returns void
language plpgsql security definer set search_path = public, extensions as $$
declare me uuid := aman_who(p_token);
begin
  if me is null then raise exception 'سجّل الأول'; end if;
  if p_number is null or p_number !~ '^[0-9]{5,15}$' then raise exception 'رقم غلط'; end if;
  if (select count(*) from aman_reports where account = me and created_at > now() - interval '1 day') >= 20 then raise exception 'وصلت لحد البلاغات النهاردة'; end if;
  insert into aman_reports (number, account) values (p_number, me) on conflict do nothing;
end $$;

drop function if exists latest_numbers(boolean);
create or replace function latest_numbers(p_token text default null) returns setof number_stats
language sql security definer set search_path = public, extensions as $$
  select * from number_stats order by at desc
  limit case (select plan from accounts where id = aman_who(p_token)) when 'basic' then 50 when 'family' then 200 when 'max' then 500 when 'pro' then 500 else 3 end
$$;

create or replace function claim_alert_v2(p_account uuid) returns jsonb
language plpgsql security definer set search_path = public as $$
declare m aman_members;
begin
  select * into m from aman_members where id = p_account for update;
  if not exists (select 1 from aman_links where a = p_account) then raise exception 'مفيش حد مربوط'; end if;
  if m.last_alert > now() - interval '1 minute' then raise exception 'استنى دقيقة قبل تنبيه تاني'; end if;
  update aman_members set last_alert = now() where id = p_account;
  return jsonb_build_object('name', m.name, 'tokens',
    (select coalesce(jsonb_agg(f.fcm), '[]'::jsonb) from aman_links l join aman_members f on f.id = l.b where l.a = p_account and f.fcm is not null));
end $$;
revoke execute on function claim_alert_v2(uuid) from public, anon, authenticated;
grant execute on function claim_alert_v2(uuid) to service_role;
