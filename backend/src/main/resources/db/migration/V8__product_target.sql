-- 타깃을 제품마다: 같은 브랜드라도 제품마다 사는 사람이 다르다 (앞치마는 홈카페·베이킹, 파우치는 가방 정리).
-- 비어 있으면 브랜드 타깃을 쓴다.
alter table products add column target text;
