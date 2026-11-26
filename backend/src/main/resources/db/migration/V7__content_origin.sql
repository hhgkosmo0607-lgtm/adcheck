-- 버전 기록: 각 버전이 어떻게 생겼는지 (처음 제작 / 직접 고침 / AI로 다시 씀 / 되돌림)와 한 줄 설명.
alter table contents add column origin text not null default 'GENERATE'
    check (origin in ('GENERATE', 'EDIT', 'REWRITE', 'RESTORE'));
alter table contents add column note text;
