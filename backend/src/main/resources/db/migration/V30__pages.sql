-- 블로그 광고글·쇼핑몰 상세페이지 (page 모듈). 제품의 사실 목록으로 만들고, 초안·검수 결과를 jsonb로 둔다.
create table pages (
    id          uuid primary key default gen_random_uuid(),
    user_id     uuid not null references users(id) on delete cascade,
    brand_id    uuid not null references brands(id) on delete cascade,
    product_id  uuid not null references products(id) on delete cascade,
    kind        text not null check (kind in ('BLOG', 'DETAIL')),
    locale      text not null default 'ko',
    status      text not null check (status in ('QUEUED', 'RUNNING', 'DONE', 'FAILED')),
    stage       text,
    title       text not null default '',
    options     jsonb not null default '{}'::jsonb,
    draft       jsonb not null default '{}'::jsonb,
    report      jsonb not null default '{}'::jsonb,
    dropped     jsonb not null default '[]'::jsonb,
    images      jsonb not null default '[]'::jsonb,
    error       text,
    created_at  timestamptz not null default now(),
    updated_at  timestamptz not null default now()
);
create index pages_user_product_idx on pages (user_id, product_id, created_at desc);

alter table pages enable row level security;
do $$
begin
    if exists (select 1 from pg_namespace where nspname = 'auth') then
        execute 'create policy pages_owner on pages for all to authenticated '
             || 'using (user_id = auth.uid()) with check (user_id = auth.uid())';
    end if;
end $$;

comment on table pages is '제품의 사실 목록으로 만든 블로그 광고글·쇼핑몰 상세페이지와 그 검수 결과';
comment on column pages.id is '글 ID';
comment on column pages.user_id is '회원 ID (users.id). 사용자 분리 기준, 회원 삭제 시 함께 삭제';
comment on column pages.brand_id is '브랜드 ID (brands.id), 브랜드 삭제 시 함께 삭제';
comment on column pages.product_id is '제품 ID (products.id), 제품 삭제 시 함께 삭제';
comment on column pages.kind is '글 종류: BLOG(블로그 광고글) / DETAIL(쇼핑몰 상세페이지)';
comment on column pages.locale is '글의 언어. 지금은 ko만 만든다';
comment on column pages.status is '제작 상태: QUEUED / RUNNING / DONE / FAILED';
comment on column pages.stage is '진행 단계: WRITE / LOCK / REVIEW / RENDER; 만드는 중이 아니면 null';
comment on column pages.title is '글 제목 (draft.title과 같다). 목록 표시용, 만들기 전에는 빈 글';
comment on column pages.options is '만들 때 고른 것 JSON: includePrice(가격 넣기)·mustInclude(꼭 넣을 내용)·tone(말투 메모)';
comment on column pages.draft is '초안 JSON: title과 sections[kind·heading·photoId·blocks[type·text·factIds]]';
comment on column pages.report is '검수 결과 JSON: findings[rule·severity·sectionIndex·blockIndex·found·suggest·message]';
comment on column pages.dropped is '사실과 맞지 않아 뺀 글 JSON 목록: text(뺀 글)·reason(이유)';
comment on column pages.images is '상세페이지 이미지의 저장 경로 JSON 목록 (위에서부터 순서대로); 블로그는 빈 목록';
comment on column pages.error is '실패 문구; 실패하지 않았으면 null';
comment on column pages.created_at is '요청 시각';
comment on column pages.updated_at is '고친 시각';

-- 작업 종류에 글 제작(PAGE)이 더해졌다. PAGE 작업은 request_id 없이 payload.pageId로 글을 가리킨다.
comment on column jobs.kind is 'GENERATE(광고 제작) / PUBLISH(인스타 게시) / PAGE(블로그 글·상세페이지 제작)';
comment on column jobs.payload is '작업 입력과 처리 결과 JSON (결과물 ID·게시 ID·글 ID(pageId)·미룬 횟수 등); 작업 처리기가 읽고 결과를 합친다';
comment on column jobs.progress is '화면 표시용 단계: PLAN / COPY / REVIEW / PHOTO / DESIGN / RENDER / PUBLISH, 글 제작은 WRITE / LOCK / REVIEW / RENDER 등; null이면 단계 미기록';
