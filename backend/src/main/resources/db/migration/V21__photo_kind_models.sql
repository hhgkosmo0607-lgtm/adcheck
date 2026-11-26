-- 사진 종류 붙이기: 사진을 올릴 때 AI가 한 번 보고 PRODUCT·DETAIL·SCENE 중 하나를 붙인다.
-- 이미지를 보므로 사진 고르기(PHOTO)와 같은 등급별 모델을 기본으로 둔다.
insert into model_config (stage, tier, model, fallback_model)
select 'PHOTO_KIND', tier, model, fallback_model from model_config where stage = 'PHOTO';
