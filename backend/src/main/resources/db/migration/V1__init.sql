-- Briefly 스키마 v1 (설계서 13장)
-- 모든 테이블은 user_id를 가진다. Spring Boot는 서버 권한으로 붙으므로
-- 사용자 분리는 코드의 공통 계층(UserScopedJdbc)이 1차로 막고, RLS는 이중 안전장치다 (V2).

create table users (
    id              uuid primary key,             -- Supabase auth.users.id 와 같은 값
    email           text not null,
    nickname        text,
    credit_balance  integer not null default 0,
    model_tier      text not null default 'BASIC',
    created_at      timestamptz not null default now()
);

create table ai_connections (
    id              uuid primary key default gen_random_uuid(),
    user_id         uuid not null references users(id) on delete cascade,
    provider        text not null default 'OPENROUTER',
    key_encrypted   text,
    key_last4       text,
    key_version     integer,
    status          text not null,
    connected_at    timestamptz not null default now(),
    last_used_at    timestamptz,
    unique (user_id, provider)
);

create table brands (
    id              uuid primary key default gen_random_uuid(),
    user_id         uuid not null references users(id) on delete cascade,
    name            text not null,
    product_name    text,
    price           text,
    sales_url       text,
    target          text,
    tone            jsonb not null default '{}'::jsonb,   -- {honorific, emoji, personality}
    category        text not null default 'GENERAL',      -- 품목 분류
    forbidden_terms jsonb not null default '[]'::jsonb,
    brand_rules     jsonb not null default '[]'::jsonb,
    design          jsonb not null default '{}'::jsonb,   -- {primaryColor, font, logoAssetId}
    created_at      timestamptz not null default now(),
    updated_at      timestamptz not null default now()
);
create index brands_user_idx on brands(user_id);

create table brand_facts (
    id              uuid primary key default gen_random_uuid(),
    user_id         uuid not null references users(id) on delete cascade,
    brand_id        uuid not null references brands(id) on delete cascade,
    code            text not null,                        -- fact_01, fact_02 ...
    content         text not null,                        -- 장점: 보온 12시간
    evidence        text,                                 -- 근거: 자체 시험 결과 (없으면 핵심 메시지로 못 씀)
    created_at      timestamptz not null default now(),
    unique (brand_id, code)
);
create index brand_facts_user_idx on brand_facts(user_id);

create table assets (
    id              uuid primary key default gen_random_uuid(),
    user_id         uuid not null references users(id) on delete cascade,
    brand_id        uuid not null references brands(id) on delete cascade,
    kind            text not null,                        -- LOGO / PRODUCT / SCENE / DETAIL
    storage_path    text not null,
    content_type    text not null,
    original_name   text,
    created_at      timestamptz not null default now()
);
create index assets_user_idx on assets(user_id);

create table ig_accounts (
    id                  uuid primary key default gen_random_uuid(),
    user_id             uuid not null references users(id) on delete cascade,
    brand_id            uuid not null references brands(id) on delete cascade,
    ig_user_id          text not null,
    username            text not null,
    profile_picture_url text,
    account_type        text,
    account_nature      text not null default 'OFFICIAL',   -- OFFICIAL / PROMOTION
    token_encrypted     text,
    token_last4         text,
    key_version         integer,
    scopes              jsonb not null default '[]'::jsonb,
    expires_at          timestamptz,
    status              text not null,                      -- CONNECTED / NEEDS_REFRESH / EXPIRED / DISCONNECTED
    connected_at        timestamptz not null default now(),
    refreshed_at        timestamptz,
    last_used_at        timestamptz,
    unique (brand_id)                                       -- 브랜드 하나에 인스타 계정 하나
);
create index ig_accounts_user_idx on ig_accounts(user_id);

create table oauth_states (
    state           text primary key,
    user_id         uuid not null references users(id) on delete cascade,
    brand_id        uuid,
    provider        text not null,
    created_at      timestamptz not null default now()
);

create table connection_events (
    id              bigserial primary key,
    user_id         uuid not null references users(id) on delete cascade,
    provider        text not null,
    connection_id   uuid,
    event           text not null,                        -- CONNECTED / REFRESHED / REFRESH_FAILED / DISCONNECTED / USED / ERROR
    detail          text,
    created_at      timestamptz not null default now()
);
create index connection_events_user_idx on connection_events(user_id);

create table requests (
    id              uuid primary key default gen_random_uuid(),
    user_id         uuid not null references users(id) on delete cascade,
    brand_id        uuid references brands(id) on delete cascade,
    raw_text        text not null,
    brief           jsonb not null default '{}'::jsonb,   -- BriefDraft
    status          text not null,                        -- NEEDS_INPUT / QUEUED / RUNNING / DONE / FAILED
    created_at      timestamptz not null default now(),
    updated_at      timestamptz not null default now()
);
create index requests_user_idx on requests(user_id);

create table jobs (
    id              uuid primary key default gen_random_uuid(),
    user_id         uuid not null references users(id) on delete cascade,
    request_id      uuid references requests(id) on delete cascade,
    kind            text not null,                        -- GENERATE / PUBLISH
    status          text not null,                        -- QUEUED / RUNNING / DONE / FAILED
    attempts        integer not null default 0,
    max_attempts    integer not null default 2,
    payload         jsonb not null default '{}'::jsonb,
    progress        text,                                 -- 화면 표시용 단계: PLAN / COPY / REVIEW / RENDER
    error           text,
    run_after       timestamptz not null default now(),
    locked_at       timestamptz,
    created_at      timestamptz not null default now(),
    updated_at      timestamptz not null default now()
);
create index jobs_pick_idx on jobs(status, run_after) where status = 'QUEUED';
create index jobs_user_idx on jobs(user_id);

create table contents (
    id              uuid primary key default gen_random_uuid(),
    user_id         uuid not null references users(id) on delete cascade,
    request_id      uuid not null references requests(id) on delete cascade,
    version         integer not null,
    plan            jsonb,
    copy            jsonb,                                -- CopyResult
    card_paths      jsonb not null default '[]'::jsonb,
    caption         text,
    knowledge_confirmed boolean not null default false,
    usage           jsonb not null default '[]'::jsonb,   -- 단계별 모델·토큰·비용
    duration_ms     bigint,
    created_at      timestamptz not null default now(),
    unique (request_id, version)
);
create index contents_user_idx on contents(user_id);

create table reviews (
    id              uuid primary key default gen_random_uuid(),
    user_id         uuid not null references users(id) on delete cascade,
    content_id      uuid not null references contents(id) on delete cascade,
    round           integer not null,
    passed          boolean not null,
    issues          jsonb not null default '[]'::jsonb,
    created_at      timestamptz not null default now()
);
create index reviews_user_idx on reviews(user_id);

create table approvals (
    id              uuid primary key default gen_random_uuid(),
    user_id         uuid not null references users(id) on delete cascade,
    content_id      uuid not null references contents(id) on delete cascade,
    token_hash      text not null unique,
    expires_at      timestamptz not null,
    status          text not null,
    feedback        jsonb not null default '[]'::jsonb,
    created_at      timestamptz not null default now()
);

create table posts (
    id              uuid primary key default gen_random_uuid(),
    user_id         uuid not null references users(id) on delete cascade,
    content_id      uuid not null references contents(id) on delete cascade,
    ig_account_id   uuid references ig_accounts(id) on delete set null,
    scheduled_at    timestamptz,
    ig_media_id     text,
    permalink       text,
    status          text not null,                        -- QUEUED / PUBLISHED / FAILED
    error           text,
    created_at      timestamptz not null default now(),
    published_at    timestamptz
);
create index posts_user_idx on posts(user_id);

create table credit_ledger (
    id              bigserial primary key,
    user_id         uuid not null references users(id) on delete cascade,
    delta           integer not null,
    reason          text not null,
    job_id          uuid,
    ai_cost_usd     numeric(12, 6),
    created_at      timestamptz not null default now()
);

-- 운영자용 설정 테이블 (user_id 없음)
create table prompt_templates (
    id              uuid primary key default gen_random_uuid(),
    stage           text not null,
    template        text,
    version         integer not null,
    body            text not null,
    active          boolean not null default false,
    created_at      timestamptz not null default now(),
    unique (stage, template, version)
);

create table model_config (
    stage           text not null,                        -- BRIEF / PLAN / COPY / REVIEW / PHOTO
    tier            text not null,                        -- BASIC / HIGH / SAVING
    model           text not null,
    fallback_model  text,
    primary key (stage, tier)
);

-- 시작용 가설 배정 (설계서 9장). 검수는 카피와 다른 계열, 예비 모델은 다른 회사.
insert into model_config (stage, tier, model, fallback_model) values
    ('BRIEF',  'BASIC', 'google/gemini-3.5-flash-lite', 'openai/gpt-6-luna'),
    ('PLAN',   'BASIC', 'anthropic/claude-sonnet-5.5',  'google/gemini-3.8-flash'),
    ('COPY',   'BASIC', 'anthropic/claude-sonnet-5.5',  'google/gemini-3.8-flash'),
    ('REVIEW', 'BASIC', 'openai/gpt-6.1-sol',           'google/gemini-3.8-flash');

create table examples (
    id              uuid primary key default gen_random_uuid(),
    user_id         uuid not null references users(id) on delete cascade,
    brand_id        uuid not null references brands(id) on delete cascade,
    template        text not null,
    content_id      uuid references contents(id) on delete set null,
    copy            jsonb not null,
    created_at      timestamptz not null default now()
);
