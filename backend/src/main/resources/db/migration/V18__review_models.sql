-- 후기 찾기는 판매 페이지 글만 읽는다. 장점 찾기와 같은 등급별 모델을 기본으로 둔다.
insert into model_config (stage, tier, model, fallback_model)
select 'REVIEWS', tier, model, fallback_model from model_config where stage = 'FACTS';
