-- 호출 원가 기록부. 결과물을 만들지 못한 호출도 남긴다.
create table ai_usage (
    id uuid primary key default gen_random_uuid(),
    user_id uuid not null references users(id) on delete cascade,
    request_id uuid references requests(id) on delete set null,
    content_id uuid references contents(id) on delete set null,
    product_id uuid references products(id) on delete set null,
    stage text not null,
    model text not null,
    prompt_tokens integer not null default 0,
    completion_tokens integer not null default 0,
    reasoning_tokens integer not null default 0,
    cost_usd numeric,
    duration_ms bigint not null,
    outcome text not null check (outcome in ('SUCCEEDED', 'FAILED')),
    created_at timestamptz not null default now()
);
create index ai_usage_user_request on ai_usage (user_id, request_id);
alter table ai_usage enable row level security;
do $$
begin
    if exists (select 1 from pg_namespace where nspname = 'auth') then
        execute 'create policy ai_usage_owner on ai_usage for all to authenticated '
             || 'using (user_id = auth.uid()) with check (user_id = auth.uid())';
    end if;
end $$;
