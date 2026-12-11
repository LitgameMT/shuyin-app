-- 006_room_members.sql
-- 查询群组成员列表 RPC（合并已加入频道的注册用户与发过消息的成员）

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
      u.username as username,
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

grant execute on function public.get_room_members(uuid) to anon, authenticated;
