-- 간편 모드
-- 1) 장점 찾기: AI가 판매 페이지 글과 제품 사진을 보고 장점 후보를 낸다 (사용자가 맞는 것만 고른다). 이미지를 보므로 사진 고르기와 같은 모델.
insert into model_config (stage, tier, model, fallback_model) values
    ('FACTS', 'BASIC', 'google/gemini-3.8-flash', 'openai/gpt-6.1-sol');

-- 2) 자동 게시: 검수를 통과하고 확인할 문장이 없으면 만들자마자 이 계정에 올린다. 기본은 끔 (게시 책임은 사용자).
alter table ig_accounts add column auto_publish boolean not null default false;
