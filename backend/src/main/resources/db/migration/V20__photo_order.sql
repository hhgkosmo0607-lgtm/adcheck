-- 제품 사진 순서. 맨 앞(0번) 사진이 광고의 대표(표지)다. 사용자가 끌어서 순서를 바꾼다.
-- 기존 사진은 올린 순서(created_at) 그대로 0, 1, 2 … 를 매긴다. 로고는 0으로 둔다.
alter table assets add column sort_order integer not null default 0;
update assets a set sort_order = s.n
from (select id, row_number() over (partition by product_id order by created_at, id) - 1 as n
      from assets where product_id is not null) s
where a.id = s.id;
