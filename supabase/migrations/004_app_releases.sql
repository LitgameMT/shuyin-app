-- 004_app_releases.sql
-- 应用版本检查与更新分发元数据表 + 公开安装包存储桶

create table if not exists public.app_releases (
  id uuid primary key default gen_random_uuid(),
  platform text not null, -- 'android' | 'desktop'
  version_code integer not null,
  version_name text not null,
  title text not null default '',
  release_notes jsonb not null default '[]'::jsonb,
  apk_url text not null default '',
  github_url text not null default '',
  file_size_bytes bigint not null default 0,
  created_at timestamptz not null default now(),
  unique (platform, version_code)
);

alter table public.app_releases enable row level security;

drop policy if exists "app_releases_select_all" on public.app_releases;
create policy "app_releases_select_all"
  on public.app_releases for select
  using (true);

grant usage on schema public to anon, authenticated;
grant select on public.app_releases to anon, authenticated;

-- 公开安装包存储桶（允许匿名下载，限制单文件 50MB）
insert into storage.buckets (id, name, public, file_size_limit)
values ('app-releases', 'app-releases', true, 52428800)
on conflict (id) do update set public = true, file_size_limit = 52428800;

drop policy if exists "app_releases_bucket_read" on storage.objects;
create policy "app_releases_bucket_read"
  on storage.objects for select
  using (bucket_id = 'app-releases');
