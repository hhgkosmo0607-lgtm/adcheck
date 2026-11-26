-- 제품 상세 정보: 용량·무게·소재 같은 항목·내용 줄 목록 (최대 6줄). 혼합형 상세 카드가 입력 그대로 표로 그린다.
alter table products add column specs jsonb not null default '[]'::jsonb;
