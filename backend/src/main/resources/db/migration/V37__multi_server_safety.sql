-- 서버를 여러 대로 늘려도 작업·사진 분석·크레딧이 겹치지 않게 한다 (docs/deploy.md 7장).
-- 새 표는 없다 (칸만 더한다). RLS는 V36에서 켠 그대로다.
-- 배포: 예전 서버의 작업 처리를 먼저 멈추고 하던 작업이 끝난 뒤 이 버전으로 바꾼다 (docs/deploy.md 7장 "이번 배포").

-- 1) 작업을 가져간 서버와 가져간 표. 가져갈 때마다(회수 포함) 표를 새로 받는다.
--    완료·실패·다시 시도·진행 기록·생존 신호, 그리고 처리기의 결과 저장은 이 표를 가진 RUNNING 작업에만 된다
alter table jobs add column owner uuid;
alter table jobs add column claim_token uuid;
comment on column jobs.owner is '이 작업을 가져간 서버(작업 처리기)의 번호. 서버가 뜰 때마다 새로 정한다. 확인용';
comment on column jobs.claim_token is '가져간 표: 가져갈 때마다(회수 포함) 새로 정한다. 완료·실패·생존 신호와 결과 저장은 이 표가 맞는 RUNNING 작업에만 된다';
comment on column jobs.locked_at is '생존 신호: 가져갈 때와 도는 동안 1분쯤마다 갱신한다. 오래 끊기면 다른 서버가 회수한다';

-- 2) 실패 뒤처리(처리기의 onFailed: 글·요청을 실패로 바꾸기)를 했는지. 사이에 서버가 꺼지면 회수 주기에 다시 한다
alter table jobs add column failure_handled_at timestamptz;
-- 이미 실패로 끝난 작업은 뒤처리를 한 것으로 본다 (예전 작업을 다시 건드리지 않는다).
-- 단, 대상이 아직 끝나지 않았으면 뒤처리를 못 한 것이다 (실패를 적은 뒤 뒤처리 전에 서버가 꺼졌다): 비워 두어 회수 주기가 마저 하게 한다.
--   PAGE: 글의 마지막 작업이 실패했는데 글이 대기·만드는 중. DOCUMENT: 자료의 마지막 작업이 실패했는데 자료가 대기·읽는 중.
--   PUBLISH: 그 작업의 게시가 아직 대기 중 (게시마다 작업이 하나다). GENERATE의 뒤처리는 알림뿐이라 채운다
update jobs j set failure_handled_at = j.updated_at
where j.status = 'FAILED'
  and not (
      j.kind = 'PAGE'
      and exists (select 1 from pages p where p.id::text = j.payload->>'pageId' and p.user_id = j.user_id
                  and p.status in ('QUEUED', 'RUNNING'))
      and not exists (select 1 from jobs n where n.kind = 'PAGE' and n.user_id = j.user_id
                      and n.payload->>'pageId' = j.payload->>'pageId' and n.created_at > j.created_at))
  and not (
      j.kind = 'DOCUMENT'
      and exists (select 1 from product_documents d where d.id::text = j.payload->>'documentId' and d.user_id = j.user_id
                  and d.status in ('QUEUED', 'RUNNING'))
      and not exists (select 1 from jobs n where n.kind = 'DOCUMENT' and n.user_id = j.user_id
                      and n.payload->>'documentId' = j.payload->>'documentId' and n.created_at > j.created_at))
  and not (
      j.kind = 'PUBLISH'
      and exists (select 1 from posts o where o.id::text = j.payload->>'postId' and o.user_id = j.user_id and o.status = 'QUEUED'));
-- 앞으로 넣는 작업은 "뒤처리 했음"으로 시작한다. 이 버전은 실패를 적을 때 비우고(JobQueue.fail) 뒤처리 때 다시 채운다.
-- 옛 버전으로 되돌린 동안 옛 코드가 넣거나 실패로 적은 작업은 채워진 채로 남는다 (옛 코드는 실패 뒤처리를 그 자리에서 했다).
-- 그래서 다시 이 버전으로 올려도 그 옛 실패를 다시 뒤처리하지 않는다 (그 사이 다시 만들어 끝난 글을 실패로 바꾸지 않는다)
alter table jobs alter column failure_handled_at set default now();
comment on column jobs.failure_handled_at is '실패 뒤처리(글·요청을 실패로 표시)를 한 때. 넣을 때 채워지고 실패를 적을 때 비운다. FAILED인데 비어 있으면 회수 주기에 다시 한다';
create index jobs_failure_unhandled_idx on jobs (updated_at) where status = 'FAILED' and failure_handled_at is null;

-- 3) 사진 분석을 가져간 표와 기한. 가져간 서버가 분석하는 동안 기한을 늘린다. 기한이 지나면 다른 서버가 가져간다.
--    결과 저장은 표가 맞을 때만 된다 (늦게 끝난 서버가 덮어쓰지 않는다)
alter table assets add column analysis_claim uuid;
alter table assets add column analysis_claimed_at timestamptz;
comment on column assets.analysis_claim is '사진 분석을 가져간 표. 결과 저장과 기한 늘리기는 이 표가 맞을 때만 된다';
alter table assets add column analysis_tries smallint not null default 0;
comment on column assets.analysis_tries is '사진 분석을 가져간 횟수. 분석 중 서버가 거듭 꺼지면(사진 때문일 수 있다) 정한 횟수 뒤 기본 종류로 끝낸다 (분석 전으로 영영 남지 않는다)';
comment on column assets.analysis_claimed_at is '사진 분석을 가져간(또는 기한을 늘린) 때. 기한(2분) 안에는 다른 서버가 같은 사진을 가져가지 않는다';

-- 4) AI를 부르기 전에 잡아 둔 크레딧. 쓰는 동안 기한을 늘리고, 작업으로 이어지면 비우고, 놓거나 기한이 지나면 돌려준다
alter table credit_spends add column held_until timestamptz;
comment on column credit_spends.held_until is 'AI를 부르기 전에 잡아 둔 크레딧이면 그 기한 (job_id는 잡아 둔 번호). 쓰는 동안 늘린다. 작업을 등록하면 job_id를 작업 번호로 바꾸고 비운다. 기한이 지나도 남아 있으면 돌려준다';
create index credit_spends_holds_idx on credit_spends (held_until) where held_until is not null and refunded_at is null;

-- 5) 광고 결과물을 만든 작업. 결과물을 저장(·자동 게시)한 뒤 완료를 적기 전에 서버가 꺼져 작업을 다시 돌리면,
--    새로 만들지 않고 이 결과물을 이어 쓴다 (자동 게시가 두 번 되지 않는다)
alter table contents add column job_id uuid;
comment on column contents.job_id is '이 결과물을 만든 작업 번호 (작업 밖에서 만들었으면 비어 있다). 같은 작업이 다시 돌면 새로 만들지 않고 이 결과물을 쓴다';
create index contents_job_idx on contents (job_id) where job_id is not null;
