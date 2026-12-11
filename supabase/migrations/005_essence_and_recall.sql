-- 005_essence_and_recall.sql
-- 支持群精华与消息撤回（带实时同步）

alter table public.messages
  add column if not exists is_essence boolean not null default false,
  add column if not exists essence_by text not null default '',
  add column if not exists is_recalled boolean not null default false;

drop policy if exists "messages_update_all" on public.messages;
create policy "messages_update_all"
  on public.messages for update
  using (true)
  with check (true);

grant update on public.messages to anon, authenticated;
