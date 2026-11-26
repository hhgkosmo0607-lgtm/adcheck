-- 가입 동의 기록 (설계서 15장). 고치지 않고 쌓기만 한다: 다시 동의하거나 철회하면 새 줄이 생긴다.
-- 현재 상태는 종류별 가장 최근 줄이다.
create table user_consents (
    id              uuid primary key default gen_random_uuid(),
    user_id         uuid not null references users(id) on delete cascade,
    kind            text not null check (kind in ('TERMS', 'PRIVACY', 'AGE_14', 'MARKETING')),
    version         text not null,
    agreed          boolean not null,
    created_at      timestamptz not null default now()
);
create index user_consents_user_idx on user_consents(user_id, kind, created_at desc);

alter table user_consents enable row level security;
do $$
begin
    if exists (select 1 from pg_namespace where nspname = 'auth') then
        create policy user_consents_owner on user_consents for all to authenticated
            using (user_id = auth.uid()) with check (user_id = auth.uid());
    end if;
end $$;
