-- 내 저장소 흐름 (docs/store-flow.md): 자료 문서, 사실의 상태·출처, 가게의 필수 고지.

-- 1) 제품에 올린 자료 문서. 원본은 파일 저장소에 두고, 여기에는 사실 뽑기 상태를 적는다.
create table product_documents (
    id            uuid primary key default gen_random_uuid(),
    user_id       uuid not null references users(id) on delete cascade,
    brand_id      uuid not null references brands(id) on delete cascade,
    product_id    uuid not null references products(id) on delete cascade,
    name          text not null,
    storage_path  text not null,
    content_type  text,
    status        text not null check (status in ('QUEUED', 'RUNNING', 'DONE', 'FAILED')),
    stage         text,
    unread_pages  integer not null default 0,
    error         text,
    created_at    timestamptz not null default now(),
    updated_at    timestamptz not null default now()
);
create index product_documents_user_product_idx on product_documents (user_id, product_id, created_at desc);

alter table product_documents enable row level security;
do $$
begin
    if exists (select 1 from pg_namespace where nspname = 'auth') then
        execute 'create policy product_documents_owner on product_documents for all to authenticated '
             || 'using (user_id = auth.uid()) with check (user_id = auth.uid())';
    end if;
end $$;

comment on table product_documents is '제품에 올린 자료 문서(PDF·DOCX·PPTX·XLSX·TXT·MD)와 그 문서에서 사실을 뽑는 작업의 상태';
comment on column product_documents.id is '문서 ID';
comment on column product_documents.user_id is '회원 ID (users.id). 사용자 분리 기준, 회원 삭제 시 함께 삭제';
comment on column product_documents.brand_id is '브랜드 ID (brands.id), 브랜드 삭제 시 함께 삭제';
comment on column product_documents.product_id is '제품 ID (products.id), 제품 삭제 시 함께 삭제';
comment on column product_documents.name is '올린 파일 이름 (경로 없이)';
comment on column product_documents.storage_path is '원본 파일의 저장 경로 ({userId}/products/{productId}/documents/{문서 ID}.{확장자})';
comment on column product_documents.content_type is '올릴 때 받은 파일 형식 (MIME); 없으면 null';
comment on column product_documents.status is '사실 뽑기 상태: QUEUED / RUNNING / DONE / FAILED';
comment on column product_documents.stage is '진행 단계: READ(글 읽기) / EXTRACT(사실 찾기); 진행 중이 아니면 null';
comment on column product_documents.unread_pages is '못 읽은 쪽 수: 글이 없는 쪽(스캔 등)과 분량 한도를 넘어 AI에 보내지 못한 쪽';
comment on column product_documents.error is '실패 문구; 실패하지 않았으면 null';
comment on column product_documents.created_at is '올린 시각';
comment on column product_documents.updated_at is '상태를 고친 시각';

-- 2) 사실의 상태와 출처. 기존 줄은 확정·직접 입력으로 채운다.
alter table brand_facts
    add column status          text not null default 'CONFIRMED' check (status in ('CONFIRMED', 'PENDING', 'RETIRED')),
    add column source_kind     text not null default 'MANUAL' check (source_kind in ('MANUAL', 'PAGE', 'PHOTO', 'DOCUMENT')),
    add column source_name     text,
    add column source_locator  text,
    add column quote           text,
    add column document_id     uuid references product_documents(id) on delete cascade,
    add column replaced_by     uuid references brand_facts(id) on delete set null;
create index brand_facts_document_idx on brand_facts (document_id) where document_id is not null;

comment on column brand_facts.status is '상태: CONFIRMED(확정, 글에 쓸 수 있음) / PENDING(확정 대기, 문서에서 뽑아 아직 확인 전) / RETIRED(이전 값, 글에 나오면 검수 실패)';
comment on column brand_facts.source_kind is '출처 종류: MANUAL(직접 입력) / PAGE(판매 페이지) / PHOTO(사진) / DOCUMENT(문서)';
comment on column brand_facts.source_name is '출처 이름: 문서 파일 이름 또는 판매 페이지 주소; 없으면 null';
comment on column brand_facts.source_locator is '출처 안의 위치 (예: 3쪽, 슬라이드 2, 시트 가격표); 없으면 null';
comment on column brand_facts.quote is '원문 인용; 없으면 null';
comment on column brand_facts.document_id is '이 사실을 뽑은 문서 (product_documents.id). 문서를 지우면 함께 지워진다; 문서에서 온 것이 아니면 null';
comment on column brand_facts.replaced_by is '이 값을 대신한 새 사실 (brand_facts.id). 이전 값일 때만 있고, 새 사실이 지워지면 null';

-- 3) 가게(브랜드)의 필수 고지. 글을 만들 때 골라 끝에 붙인다.
alter table brands add column required_notices jsonb not null default '[]'::jsonb;
comment on column brands.required_notices is '필수 고지 문장 JSON 목록 (예: 부가세 별도). 블로그 글·상세페이지를 만들 때 골라 끝에 붙인다';

-- 4) 작업 종류에 문서에서 사실 뽑기(DOCUMENT)가 더해졌다. request_id 없이 payload.documentId로 문서를 가리킨다.
comment on column jobs.kind is 'GENERATE(광고 제작) / PUBLISH(인스타 게시) / PAGE(블로그 글·상세페이지 제작) / DOCUMENT(문서에서 사실 뽑기)';
comment on column jobs.payload is '작업 입력과 처리 결과 JSON (결과물 ID·게시 ID·글 ID(pageId)·문서 ID(documentId)·미룬 횟수 등); 작업 처리기가 읽고 결과를 합친다';
comment on column jobs.progress is '화면 표시용 단계: PLAN / COPY / REVIEW / PHOTO / DESIGN / RENDER / PUBLISH, 글 제작은 WRITE / LOCK / REVIEW / RENDER, 문서는 READ / EXTRACT 등; null이면 단계 미기록';
comment on column pages.options is '만들 때 고른 것 JSON: includePrice(가격 넣기)·mustInclude(꼭 넣을 내용)·tone(말투 메모)·factCodes(고른 사실 번호, 비면 확정 전부)·notices(끝에 붙일 고지)';
