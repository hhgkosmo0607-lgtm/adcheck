-- 같은 요청의 제작 작업은 대기·실행 중에 하나만 둔다.
create unique index jobs_one_active_generate on jobs (user_id, request_id)
    where kind = 'GENERATE' and status in ('QUEUED', 'RUNNING');
