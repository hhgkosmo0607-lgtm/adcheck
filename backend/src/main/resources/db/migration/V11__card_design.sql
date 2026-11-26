-- AI 카드 디자인: 광고마다 AI가 짠 카드 HTML·CSS. 문장을 고쳐 다시 그릴 때도 같은 디자인을 쓴다 (없으면 기본 틀)
alter table contents add column design jsonb;

-- 모델 설정표: 디자인은 HTML·CSS를 잘 쓰는 모델. 예비는 다른 회사.
insert into model_config (stage, tier, model, fallback_model) values
    ('DESIGN', 'BASIC', 'anthropic/claude-sonnet-5.5', 'google/gemini-3.8-flash');
