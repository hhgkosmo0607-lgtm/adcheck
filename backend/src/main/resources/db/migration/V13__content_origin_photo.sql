-- 버전 기록: 결과 화면에서 카드 사진을 바꾼 버전 (PHOTO)
alter table contents drop constraint contents_origin_check;
alter table contents add constraint contents_origin_check
    check (origin in ('GENERATE', 'EDIT', 'REWRITE', 'RESTORE', 'PHOTO'));
