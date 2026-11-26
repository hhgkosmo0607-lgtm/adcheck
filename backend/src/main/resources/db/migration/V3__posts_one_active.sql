-- 같은 결과물을 동시에 두 번 게시하지 못하게 한다 (진행 중이거나 게시 완료된 기록은 결과물당 하나).
-- 실패한 기록은 여러 개 있어도 되므로 다시 게시할 수 있다.
create unique index posts_one_active on posts(content_id) where status in ('QUEUED', 'PUBLISHED');
