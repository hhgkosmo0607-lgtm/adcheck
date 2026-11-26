-- 폰 알림을 받을 기기 (앱이 켜질 때 등록, 로그아웃 때 해제). token은 FCM 등록 토큰
-- 같은 기기에서 다른 계정으로 로그인하면 그 계정으로 옮긴다 (token이 기본 키)
create table devices (
    token       text primary key,
    user_id     uuid not null references users(id) on delete cascade,
    platform    text not null check (platform in ('IOS', 'ANDROID')),
    created_at  timestamptz not null default now(),
    updated_at  timestamptz not null default now()
);
create index devices_user_id on devices (user_id);

alter table devices enable row level security;
do $$
begin
    if exists (select 1 from pg_namespace where nspname = 'auth') then
        execute 'create policy devices_owner on devices for all to authenticated '
             || 'using (user_id = auth.uid()) with check (user_id = auth.uid())';
    end if;
end $$;
