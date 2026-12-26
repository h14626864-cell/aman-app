create table profiles (id uuid primary key references auth.users on delete cascade, phone text, name text, birth_date date, gender text);
create table reports (number text check (number ~ '^[0-9]{5,15}$'), user_id uuid references auth.users on delete cascade, created_at timestamptz default now(), primary key (number, user_id));
create table verified_numbers (number text primary key, created_at timestamptz default now());
create table members (id uuid primary key references auth.users on delete cascade, name text default '', token text, pro boolean default false, code text unique, last_alert timestamptz);
create table links (a uuid references members on delete cascade, b uuid references members on delete cascade, primary key (a, b));

-- No policies on purpose: the app reaches the tables only through the functions below.
alter table profiles enable row level security;
alter table reports enable row level security;
alter table verified_numbers enable row level security;
alter table members enable row level security;
alter table links enable row level security;

create function save_profile(p_phone text, p_name text, p_birth date, p_gender text) returns void
language sql security definer set search_path = public as $$
  insert into profiles values (auth.uid(), p_phone, p_name, p_birth, p_gender)
  on conflict (id) do update set phone = excluded.phone, name = excluded.name, birth_date = excluded.birth_date, gender = excluded.gender;
$$;

create function report_number(p_number text) returns void
language plpgsql security definer set search_path = public as $$
declare me uuid := auth.uid(); today int;
begin
  if me is null then raise exception 'سجّل الأول'; end if;
  if p_number is null or p_number !~ '^[0-9]{5,15}$' then raise exception 'رقم غلط'; end if;
  -- حد يومي لكل مستخدم: من غيره حساب واحد يقدر يبلّغ على أرقام مالهاش نهاية.
  select count(*) into today from reports where user_id = me and created_at > now() - interval '1 day';
  if today >= 20 then raise exception 'وصلت لحد البلاغات النهاردة'; end if;
  insert into reports (number, user_id) values (p_number, me)
  on conflict (number, user_id) do nothing;
end $$;

create view number_stats as
  select number, sum(c)::int as reports, bool_or(v) as verified, max(at) as at from (
    select number, 1 as c, false as v, created_at as at from reports
    union all select number, 0, true, created_at from verified_numbers) x
  group by number;
revoke all on number_stats from anon, authenticated;

create function find_number(p_number text) returns setof number_stats
language sql security definer set search_path = public as $$ select * from number_stats where number = p_number $$;

-- p_pro مقبول للتوافق بس مش بيتصدّق: الخطة بتتقرأ من members على السيرفر.
create function latest_numbers(p_pro boolean default false) returns setof number_stats
language sql security definer set search_path = public as $$
  select * from number_stats order by at desc
  limit case when coalesce((select pro from members where id = auth.uid()), false) then 500 else 3 end
$$;

create function family(p_action text, p_name text default null, p_token text default null, p_pro boolean default false, p_code text default null, p_other uuid default null) returns jsonb
language plpgsql security definer set search_path = public as $$
declare me uuid := auth.uid(); target members;
begin
  if me is null then raise exception 'سجّل الأول'; end if;
  if p_action = 'register' then
    insert into members (id, code) values (me, upper(substr(md5(gen_random_uuid()::text), 1, 8))) on conflict (id) do nothing;
    -- p_pro مقبول للتوافق بس مش بيتكتب: الخطة لازم تيجي من تحقق شراء Play على السيرفر،
    -- وأي عميل يقدر يبعت true لنفسه.
    update members set name = coalesce(left(p_name, 40), name), token = coalesce(p_token, token) where id = me;
  elsif p_action = 'link' then
    select * into target from members where code = upper(p_code) and id <> me;
    if target.id is null then raise exception 'الكود غلط'; end if;
    perform 1 from members where id in (me, target.id) order by id for update;
    if not exists (select 1 from links where a = me and b = target.id) then
      if not (select pro from members where id = me) and exists (select 1 from links where a = me) then raise exception 'Lite بتربط شخص واحد بس'; end if;
      if not target.pro and exists (select 1 from links where a = target.id) then raise exception 'الشخص التاني وصل للحد بتاعه'; end if;
      insert into links values (me, target.id), (target.id, me);
    end if;
  elsif p_action = 'unlink' then
    delete from links where (a = me and b = p_other) or (a = p_other and b = me);
  end if;
  return (select jsonb_build_object('code', m.code, 'name', m.name, 'family',
    coalesce((select jsonb_agg(jsonb_build_object('id', f.id, 'name', f.name)) from links l join members f on f.id = l.b where l.a = me), '[]'::jsonb))
    from members m where m.id = me);
end $$;

create function claim_alert(p_user uuid) returns jsonb
language plpgsql security definer set search_path = public as $$
declare m members;
begin
  select * into m from members where id = p_user for update;
  if not exists (select 1 from links where a = p_user) then raise exception 'مفيش حد مربوط'; end if;
  if m.last_alert > now() - interval '1 minute' then raise exception 'استنى دقيقة قبل تنبيه تاني'; end if;
  update members set last_alert = now() where id = p_user;
  return jsonb_build_object('name', m.name, 'tokens',
    (select coalesce(jsonb_agg(f.token), '[]'::jsonb) from links l join members f on f.id = l.b where l.a = p_user and f.token is not null));
end $$;
revoke execute on function claim_alert(uuid) from public, anon, authenticated;
