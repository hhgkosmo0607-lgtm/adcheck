-- 상세 정보 후보 찾기는 장점 찾기와 같은 기본 모델을 쓴다.
insert into model_config (stage, tier, model, fallback_model)
select 'SPECS', tier, model, fallback_model from model_config where stage = 'FACTS';
