alter table brands add column last_used_at timestamptz;
comment on column brands.last_used_at is '이 브랜드로 광고를 마지막으로 요청한 시각. 사용한 적이 없으면 null';

update brands b
set last_used_at = r.last_used_at
from (
    select user_id, brand_id, max(created_at) as last_used_at
    from requests
    group by user_id, brand_id
) r
where b.user_id = r.user_id and b.id = r.brand_id;
