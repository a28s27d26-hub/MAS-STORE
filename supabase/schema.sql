create extension if not exists pgcrypto;

create table if not exists apps (
  id uuid primary key default gen_random_uuid(),
  name text not null,
  package_name text not null unique,
  developer text default 'MAS STUDIO',
  category text default 'أدوات',
  description text default '',
  icon_url text default '',
  screenshots jsonb default '[]'::jsonb,
  version_name text default '1.0',
  version_code int default 1,
  apk_url text default '',
  apk_size bigint default 0,
  min_android text default 'أندرويد ٧ أو أحدث',
  changelog text default '',
  rating numeric default 5.0,
  downloads int default 0,
  published boolean default true,
  featured boolean default false,
  created_at timestamptz default now(),
  updated_at timestamptz default now()
);

create table if not exists downloads (
  id bigserial primary key,
  app_id uuid references apps(id) on delete cascade,
  device_id text not null,
  version_code int default 0,
  created_at timestamptz default now(),
  unique (app_id, device_id, version_code)
);

create table if not exists reviews (
  id uuid primary key default gen_random_uuid(),
  app_id uuid references apps(id) on delete cascade,
  author text not null,
  rating int default 5,
  body text default '',
  created_at timestamptz default now()
);

create table if not exists developer_requests (
  id uuid primary key default gen_random_uuid(),
  name text not null,
  contact text default '',
  idea text default '',
  created_at timestamptz default now()
);

create table if not exists admin_keys (
  id int primary key default 1,
  hash text not null,
  created_at timestamptz default now()
);

create table if not exists admin_sessions (
  token text primary key,
  created_at timestamptz default now()
);

alter table apps enable row level security;
alter table downloads enable row level security;
alter table reviews enable row level security;
alter table developer_requests enable row level security;
alter table admin_keys enable row level security;
alter table admin_sessions enable row level security;

drop policy if exists apps_public_read on apps;
create policy apps_public_read on apps for select using (published);

drop policy if exists reviews_public_read on reviews;
create policy reviews_public_read on reviews for select using (true);

grant usage on schema public to anon, authenticated;
grant select on apps to anon;
grant select on reviews to anon;

create or replace function _admin_ok(p_token text) returns boolean
language sql security definer set search_path = public, extensions as $$
  select exists(select 1 from admin_sessions where token = p_token);
$$;

create or replace function register_download(p_app uuid, p_device text, p_version int) returns void
language plpgsql security definer set search_path = public, extensions as $$
begin
  insert into downloads(app_id, device_id, version_code) values (p_app, p_device, p_version)
  on conflict (app_id, device_id, version_code) do nothing;
  if found then
    update apps set downloads = downloads + 1 where id = p_app;
  end if;
end $$;

create or replace function developer_request(p_name text, p_contact text, p_idea text) returns void
language plpgsql security definer set search_path = public, extensions as $$
begin
  insert into developer_requests(name, contact, idea) values (p_name, p_contact, p_idea);
end $$;

create or replace function admin_bootstrap(p_key text) returns text
language plpgsql security definer set search_path = public, extensions as $$
declare t text;
begin
  if exists(select 1 from admin_keys) then return null; end if;
  if p_key is null or length(p_key) < 6 then return null; end if;
  insert into admin_keys(id, hash) values (1, encode(digest(p_key, 'sha256'), 'hex'));
  t := encode(gen_random_bytes(24), 'hex');
  insert into admin_sessions(token) values (t);
  return t;
end $$;

create or replace function admin_login(p_key text) returns text
language plpgsql security definer set search_path = public, extensions as $$
declare t text;
begin
  if not exists(select 1 from admin_keys where hash = encode(digest(p_key, 'sha256'), 'hex')) then
    return null;
  end if;
  t := encode(gen_random_bytes(24), 'hex');
  insert into admin_sessions(token) values (t);
  return t;
end $$;

create or replace function admin_apps(p_token text) returns jsonb
language plpgsql security definer set search_path = public, extensions as $$
begin
  if not _admin_ok(p_token) then raise exception 'unauthorized'; end if;
  return coalesce((select jsonb_agg(to_jsonb(a) order by a.created_at desc) from apps a), '[]'::jsonb);
end $$;

create or replace function admin_stats(p_token text) returns jsonb
language plpgsql security definer set search_path = public, extensions as $$
declare v jsonb;
begin
  if not _admin_ok(p_token) then raise exception 'unauthorized'; end if;
  select jsonb_build_object(
    'downloads_total', coalesce((select sum(downloads) from apps), 0),
    'apps_count', (select count(*) from apps),
    'drafts', (select count(*) from apps where not published),
    'rating', coalesce((select round(avg(rating), 1) from apps), 5.0),
    'today', (select count(*) from downloads where created_at >= date_trunc('day', now())),
    'week', (select count(*) from downloads where created_at >= now() - interval '7 days'),
    'series', (
      select coalesce(jsonb_agg(jsonb_build_object('d', to_char(days.d, 'MM-DD'), 'c', coalesce(x.c, 0)) order by days.d), '[]'::jsonb)
      from (select generate_series(date_trunc('day', now()) - interval '6 days', date_trunc('day', now()), interval '1 day') as d) days
      left join (select date_trunc('day', created_at) as dd, count(*) c from downloads where created_at >= now() - interval '7 days' group by 1) x
        on x.dd = days.d
    )
  ) into v;
  return v;
end $$;

create or replace function admin_save_app(p_token text, p_app jsonb) returns jsonb
language plpgsql security definer set search_path = public, extensions as $$
declare v_id uuid;
begin
  if not _admin_ok(p_token) then raise exception 'unauthorized'; end if;
  v_id := nullif(p_app->>'id', '')::uuid;
  if v_id is null then
    insert into apps (name, package_name, developer, category, description, icon_url, version_name, version_code,
                      apk_url, apk_size, min_android, changelog, published, featured)
    values (p_app->>'name', p_app->>'package_name', coalesce(p_app->>'developer', 'MAS STUDIO'),
            coalesce(p_app->>'category', 'أدوات'), coalesce(p_app->>'description', ''),
            coalesce(p_app->>'icon_url', ''), coalesce(p_app->>'version_name', '1.0'),
            coalesce((p_app->>'version_code')::int, 1), coalesce(p_app->>'apk_url', ''),
            coalesce((p_app->>'apk_size')::bigint, 0), coalesce(p_app->>'min_android', 'أندرويد ٧ أو أحدث'),
            coalesce(p_app->>'changelog', ''), coalesce((p_app->>'published')::boolean, true),
            coalesce((p_app->>'featured')::boolean, false))
    on conflict (package_name) do update set
      name = excluded.name, developer = excluded.developer, category = excluded.category,
      description = excluded.description, icon_url = excluded.icon_url, version_name = excluded.version_name,
      version_code = excluded.version_code, apk_url = excluded.apk_url, apk_size = excluded.apk_size,
      min_android = excluded.min_android, changelog = excluded.changelog, published = excluded.published,
      featured = excluded.featured, updated_at = now()
    returning id into v_id;
  else
    update apps set
      name = coalesce(p_app->>'name', name),
      package_name = coalesce(p_app->>'package_name', package_name),
      developer = coalesce(p_app->>'developer', developer),
      category = coalesce(p_app->>'category', category),
      description = coalesce(p_app->>'description', description),
      icon_url = coalesce(p_app->>'icon_url', icon_url),
      version_name = coalesce(p_app->>'version_name', version_name),
      version_code = coalesce((p_app->>'version_code')::int, version_code),
      apk_url = coalesce(p_app->>'apk_url', apk_url),
      apk_size = coalesce((p_app->>'apk_size')::bigint, apk_size),
      min_android = coalesce(p_app->>'min_android', min_android),
      changelog = coalesce(p_app->>'changelog', changelog),
      published = coalesce((p_app->>'published')::boolean, published),
      featured = coalesce((p_app->>'featured')::boolean, featured),
      updated_at = now()
    where id = v_id;
  end if;
  return jsonb_build_object('id', v_id);
end $$;

create or replace function admin_delete_app(p_token text, p_app uuid) returns void
language plpgsql security definer set search_path = public, extensions as $$
begin
  if not _admin_ok(p_token) then raise exception 'unauthorized'; end if;
  delete from apps where id = p_app;
end $$;

create or replace function admin_dev_requests(p_token text) returns jsonb
language plpgsql security definer set search_path = public, extensions as $$
begin
  if not _admin_ok(p_token) then raise exception 'unauthorized'; end if;
  return coalesce((select jsonb_agg(to_jsonb(d) order by d.created_at desc) from developer_requests d), '[]'::jsonb);
end $$;

create or replace function admin_downloads(p_token text, p_app uuid) returns jsonb
language plpgsql security definer set search_path = public, extensions as $$
begin
  if not _admin_ok(p_token) then raise exception 'unauthorized'; end if;
  return coalesce((select jsonb_agg(jsonb_build_object('device', device_id, 'version', version_code, 'at', created_at) order by created_at desc)
                   from downloads where app_id = p_app limit 200), '[]'::jsonb);
end $$;

grant execute on function register_download(uuid, text, int) to anon;
grant execute on function developer_request(text, text, text) to anon;
grant execute on function admin_bootstrap(text) to anon;
grant execute on function admin_login(text) to anon;
grant execute on function admin_apps(text) to anon;
grant execute on function admin_stats(text) to anon;
grant execute on function admin_save_app(text, jsonb) to anon;
grant execute on function admin_delete_app(text, uuid) to anon;
grant execute on function admin_dev_requests(text) to anon;
grant execute on function admin_downloads(text, uuid) to anon;

insert into storage.buckets (id, name, public) values ('store', 'store', true)
on conflict (id) do update set public = true;

drop policy if exists store_public_read on storage.objects;
create policy store_public_read on storage.objects for select using (bucket_id = 'store');

drop policy if exists store_anon_upload on storage.objects;
create policy store_anon_upload on storage.objects for insert to anon with check (bucket_id = 'store');

drop policy if exists store_anon_update on storage.objects;
create policy store_anon_update on storage.objects for update to anon using (bucket_id = 'store');
