-- ============================================================
-- 鼠音 (Shuyin) v1.1.0 - 极简账号密码 + 频道云端同步 + 频道改名
-- 作者: 白玖
-- ============================================================

create extension if not exists pgcrypto;

-- 1. 极简账号表（仅用户名 + 加密密码 + 昵称，无需邮箱/手机号）
create table if not exists public.app_users (
    id uuid primary key default gen_random_uuid(),
    username text not null unique,
    password_hash text not null,
    nickname text not null,
    created_at timestamptz not null default now(),
    constraint app_users_username_len check (char_length(username) between 2 and 32)
);

-- 2. 用户已加入频道关联表（手机与电脑无缝同步频道列表）
create table if not exists public.user_rooms (
    user_id uuid not null references public.app_users(id) on delete cascade,
    room_id uuid not null references public.rooms(id) on delete cascade,
    joined_at timestamptz not null default now(),
    primary key (user_id, room_id)
);

create index if not exists idx_user_rooms_user on public.user_rooms (user_id, joined_at desc);

alter table public.app_users enable row level security;
alter table public.user_rooms enable row level security;

-- app_users 不开放直接 select，所有鉴权走 security definer RPC，保护 password_hash
drop policy if exists "user_rooms_all_anon" on public.user_rooms;
create policy "user_rooms_all_anon"
    on public.user_rooms for all
    to anon, authenticated
    using (true)
    with check (true);

-- 允许更新频道名称
drop policy if exists "rooms_update_all" on public.rooms;
create policy "rooms_update_all"
    on public.rooms for update
    to anon, authenticated
    using (true)
    with check (true);

-- 3. 注册账号 RPC（自动去空格转小写用户名，密码 bcrypt 加密）
create or replace function public.register_user(
    p_username text,
    p_password text,
    p_nickname text default ''
)
returns jsonb
language plpgsql
security definer
as $$
declare
    v_username text := lower(trim(p_username));
    v_nickname text := trim(coalesce(p_nickname, ''));
    v_user public.app_users;
begin
    if char_length(v_username) < 2 or char_length(v_username) > 32 then
        return jsonb_build_object('ok', false, 'error', '账号长度需为 2~32 位');
    end if;
    if char_length(coalesce(p_password, '')) < 4 then
        return jsonb_build_object('ok', false, 'error', '密码长度至少 4 位');
    end if;
    if v_nickname = '' then
        v_nickname := v_username;
    end if;

    if exists (select 1 from public.app_users where username = v_username) then
        return jsonb_build_object('ok', false, 'error', '该账号已被注册，请直接登录或换一个账号');
    end if;

    insert into public.app_users (username, password_hash, nickname)
    values (v_username, crypt(p_password, gen_salt('bf')), v_nickname)
    returning * into v_user;

    return jsonb_build_object(
        'ok', true,
        'user', jsonb_build_object(
            'id', v_user.id,
            'username', v_user.username,
            'nickname', v_user.nickname
        )
    );
end;
$$;

-- 4. 登录账号 RPC
create or replace function public.login_user(
    p_username text,
    p_password text
)
returns jsonb
language plpgsql
security definer
as $$
declare
    v_username text := lower(trim(p_username));
    v_user public.app_users;
begin
    select * into v_user
    from public.app_users
    where username = v_username;

    if v_user.id is null or v_user.password_hash <> crypt(coalesce(p_password, ''), v_user.password_hash) then
        return jsonb_build_object('ok', false, 'error', '账号或密码错误');
    end if;

    return jsonb_build_object(
        'ok', true,
        'user', jsonb_build_object(
            'id', v_user.id,
            'username', v_user.username,
            'nickname', v_user.nickname
        )
    );
end;
$$;

-- 5. 修改昵称 RPC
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
    if v_nick = '' then
        return jsonb_build_object('ok', false, 'error', '昵称不能为空');
    end if;
    update public.app_users set nickname = v_nick where id = p_user_id;
    return jsonb_build_object('ok', true, 'nickname', v_nick);
end;
$$;

-- 6. 获取用户已加入的所有频道（带频道最新信息）
create or replace function public.get_user_rooms(p_user_id uuid)
returns jsonb
language sql
security definer
as $$
    select coalesce(
        jsonb_agg(
            jsonb_build_object(
                'id', r.id,
                'code', r.code,
                'name', r.name,
                'created_by', r.created_by,
                'created_at', r.created_at
            )
            order by ur.joined_at desc
        ),
        '[]'::jsonb
    )
    from public.user_rooms ur
    join public.rooms r on r.id = ur.room_id
    where ur.user_id = p_user_id;
$$;

grant execute on function public.register_user(text, text, text) to anon, authenticated;
grant execute on function public.login_user(text, text) to anon, authenticated;
grant execute on function public.update_nickname(uuid, text) to anon, authenticated;
grant execute on function public.get_user_rooms(uuid) to anon, authenticated;
