-- ============================================================
-- 鼠音 (Shuyin) - 收紧敏感写操作（兼容现有免注册客户端，防流窜脚本破坏）
-- 作者: 白玖
-- ============================================================

-- 1. 禁止匿名物理删除消息（客户端撤回全部走 soft recall: is_recalled = true）
drop policy if exists "messages_delete_own" on public.messages;
revoke delete on public.messages from anon, authenticated;

-- 2. 给消息表与房间表加字段长度边界（防超大 payload 恶意灌库）
do $$
begin
  if not exists (
    select 1 from pg_constraint where conname = 'messages_content_len'
  ) then
    alter table public.messages
      add constraint messages_content_len check (char_length(coalesce(content, '')) <= 4000) not valid;
  end if;
  if not exists (
    select 1 from pg_constraint where conname = 'messages_sender_name_len'
  ) then
    alter table public.messages
      add constraint messages_sender_name_len check (char_length(sender_name) between 1 and 64) not valid;
  end if;
  if not exists (
    select 1 from pg_constraint where conname = 'messages_image_url_len'
  ) then
    alter table public.messages
      add constraint messages_image_url_len check (char_length(coalesce(image_url, '')) <= 1024) not valid;
  end if;
  if not exists (
    select 1 from pg_constraint where conname = 'rooms_name_len'
  ) then
    alter table public.rooms
      add constraint rooms_name_len check (char_length(name) between 1 and 64) not valid;
  end if;
end $$;

-- 3. 限制 messages UPDATE 仅允许改撤回/精华状态（防止篡改他人历史正文/链接/所属房间）
create or replace function public.guard_messages_update()
returns trigger
language plpgsql
as $$
begin
  if new.id is distinct from old.id
     or new.room_id is distinct from old.room_id
     or new.sender_id is distinct from old.sender_id
     or new.sender_name is distinct from old.sender_name
     or new.msg_type is distinct from old.msg_type
     or new.content is distinct from old.content
     or new.image_url is distinct from old.image_url
     or new.douyin_meta is distinct from old.douyin_meta
     or new.reply_to is distinct from old.reply_to
     or new.created_at is distinct from old.created_at
  then
    raise exception 'Only recall/essence fields can be updated on messages';
  end if;
  return new;
end;
$$;

drop trigger if exists trg_guard_messages_update on public.messages;
create trigger trg_guard_messages_update
  before update on public.messages
  for each row
  execute function public.guard_messages_update();

-- 4. 限制 rooms UPDATE 仅允许改房间名称（防止随机脚本篡改房间暗号 code 或创建者）
create or replace function public.guard_rooms_update()
returns trigger
language plpgsql
as $$
begin
  if new.id is distinct from old.id
     or new.code is distinct from old.code
     or new.created_by is distinct from old.created_by
     or new.created_at is distinct from old.created_at
  then
    raise exception 'Only room name can be updated';
  end if;
  return new;
end;
$$;

drop trigger if exists trg_guard_rooms_update on public.rooms;
create trigger trg_guard_rooms_update
  before update on public.rooms
  for each row
  execute function public.guard_rooms_update();

-- 5. 限制 update_nickname 长度（1~40 字符）
create or replace function public.update_nickname(
    p_user_id uuid,
    p_nickname text
)
returns jsonb
language plpgsql
security definer
as $$
declare
    v_nick text := trim(coalesce(p_nickname, ''));
begin
    if char_length(v_nick) < 1 or char_length(v_nick) > 40 then
        return jsonb_build_object('ok', false, 'error', '昵称长度需为 1~40 个字符');
    end if;
    update public.app_users set nickname = v_nick where id = p_user_id;
    return jsonb_build_object('ok', true, 'nickname', v_nick);
end;
$$;

-- 6. 收紧 get_room_members：不再向匿名调用者暴露登录账号 username（客户端模型已默认空串兼容）
create or replace function public.get_room_members(p_room_id uuid)
returns jsonb
language plpgsql
security definer
as $$
declare
  v_result jsonb;
begin
  with linked as (
    select
      u.id::text as id,
      ''::text as username,
      u.nickname as nickname,
      ur.joined_at as sort_time
    from public.user_rooms ur
    join public.app_users u on u.id = ur.user_id
    where ur.room_id = p_room_id
  ),
  msg_senders as (
    select distinct on (m.sender_id)
      m.sender_id as id,
      ''::text as username,
      coalesce(nullif(m.sender_name, ''), '匿名') as nickname,
      min(m.created_at) over (partition by m.sender_id) as sort_time
    from public.messages m
    where m.room_id = p_room_id
      and m.sender_id is not null
      and m.sender_id <> ''
      and not exists (select 1 from linked l where l.id = m.sender_id)
  ),
  combined as (
    select * from linked
    union all
    select * from msg_senders
  )
  select coalesce(
    jsonb_agg(
      jsonb_build_object(
        'id', id,
        'username', username,
        'nickname', nickname
      )
      order by sort_time asc
    ),
    '[]'::jsonb
  )
  into v_result
  from combined;

  return v_result;
end;
$$;

grant execute on function public.update_nickname(uuid, text) to anon, authenticated;
grant execute on function public.get_room_members(uuid) to anon, authenticated;
