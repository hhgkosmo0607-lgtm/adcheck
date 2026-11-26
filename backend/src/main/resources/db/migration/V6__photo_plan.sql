-- 사진 고르기 (설계서 9장 "사진 검수 — 이미지 인식"). AI가 올린 사진을 보고 카드마다 어울리는 사진을 고른다.
alter table contents add column photo_plan jsonb;

-- 모델 설정표: 사진 고르기는 이미지를 볼 수 있는 모델. 예비는 다른 회사.
insert into model_config (stage, tier, model, fallback_model) values
    ('PHOTO', 'BASIC', 'google/gemini-3.8-flash', 'openai/gpt-6.1-sol');
