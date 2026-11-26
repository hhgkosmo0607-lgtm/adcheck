-- 광고 장르를 제품에 기억해 다음 광고의 기본값으로 쓴다 (장르: FASHION / GOODS / APP ...)
alter table products add column genre text;
