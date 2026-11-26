-- 광고를 지우면 저장한 예시도 함께 지운다. AI 사용량의 SET NULL은 유지한다.
alter table examples drop constraint examples_content_id_fkey;
alter table examples add constraint examples_content_id_fkey
    foreign key (content_id) references contents(id) on delete cascade;

-- 만료된 옛 로그인 대기 기록에 없는 브랜드 ID가 남아 있으면 연결만 비운다.
update oauth_states set brand_id = null
    where brand_id is not null and not exists (select 1 from brands where id = oauth_states.brand_id);
alter table oauth_states add constraint oauth_states_brand_id_fkey
    foreign key (brand_id) references brands(id) on delete cascade;

-- 광고를 지워도 끝난 작업은 남긴다. 하루 제작 한도를 오늘 만든 작업 수로 세므로, 지워서 한도가 풀리지 않게 요청 연결만 비운다.
alter table jobs drop constraint jobs_request_id_fkey;
alter table jobs add constraint jobs_request_id_fkey
    foreign key (request_id) references requests(id) on delete set null;
