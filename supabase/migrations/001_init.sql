-- ============================================================
-- 鼠音 (Shuyin) - Supabase 初始化 SQL
-- 作者: 白玖
-- 用途: 创建频道表、消息表、实时推送(Realtime)、聊天图片存储桶及保活函数
-- ============================================================

-- 1. 频道/房间表（免注册，通过房间暗号加入）
create table if not exists public.rooms (
    id uuid primary key default gen_random_uuid(),
    code text not null unique,
    name text not null,
    created_by text not null default '匿名',
    created_at timestamptz not null default now(),
    constraint rooms_code_len check (char_length(code) between 2 and 32)
);

-- 2. 消息表（支持纯文字、图片、抖音视频/图集卡片）
create table if not exists public.messages (
    id uuid primary key default gen_random_uuid(),
    room_id uuid not null references public.rooms(id) on delete cascade,
    sender_id text not null,
    sender_name text not null,
    msg_type text not null check (msg_type in ('text', 'image', 'douyin')),
    content text,
    image_url text,
    douyin_meta jsonb,
    created_at timestamptz not null default now()
);

create index if not exists idx_messages_room_created
    on public.messages (room_id, created_at desc);

create index if not exists idx_rooms_code
    on public.rooms (code);

-- 3. 开启行级安全 (RLS) 并配置匿名轻量频道策略
alter table public.rooms enable row level security;
alter table public.messages enable row level security;

drop policy if exists "rooms_select_all" on public.rooms;
create policy "rooms_select_all"
    on public.rooms for select
    to anon, authenticated
    using (true);

drop policy if exists "rooms_insert_all" on public.rooms;
create policy "rooms_insert_all"
    on public.rooms for insert
    to anon, authenticated
    with check (true);

drop policy if exists "messages_select_all" on public.messages;
create policy "messages_select_all"
    on public.messages for select
    to anon, authenticated
    using (true);

drop policy if exists "messages_insert_all" on public.messages;
create policy "messages_insert_all"
    on public.messages for insert
    to anon, authenticated
    with check (true);

drop policy if exists "messages_delete_own" on public.messages;
create policy "messages_delete_own"
    on public.messages for delete
    to anon, authenticated
    using (true);

-- 4. 开启 Realtime 实时推送（前台聊天流秒收新消息）
do $$
begin
    if not exists (
        select 1
        from pg_publication_tables
        where pubname = 'supabase_realtime'
          and schemaname = 'public'
          and tablename = 'messages'
    ) then
        alter publication supabase_realtime add table public.messages;
    end if;
end $$;

-- 5. 创建聊天图片存储桶 (chat-images)，免费额度 1GB，客户端会压缩上传
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values (
    'chat-images',
    'chat-images',
    true,
    5242880, -- 单张上限 5MB
    array['image/jpeg', 'image/png', 'image/webp', 'image/gif']
)
on conflict (id) do update set
    public = excluded.public,
    file_size_limit = excluded.file_size_limit,
    allowed_mime_types = excluded.allowed_mime_types;

drop policy if exists "chat_images_public_read" on storage.objects;
create policy "chat_images_public_read"
    on storage.objects for select
    to anon, authenticated
    using (bucket_id = 'chat-images');

drop policy if exists "chat_images_public_upload" on storage.objects;
create policy "chat_images_public_upload"
    on storage.objects for insert
    to anon, authenticated
    with check (bucket_id = 'chat-images');

-- 6. 防休眠健康检查 RPC（供 GitHub Actions 每日保活调用）
create or replace function public.health_check()
returns jsonb
language sql
security definer
as $$
    select jsonb_build_object(
        'status', 'ok',
        'app', 'shuyin',
        'server_time', now()
    );
$$;

grant execute on function public.health_check() to anon, authenticated;
