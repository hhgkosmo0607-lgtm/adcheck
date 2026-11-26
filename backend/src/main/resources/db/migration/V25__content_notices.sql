alter table contents add column notices jsonb not null default '[]'::jsonb;

comment on column contents.notices is '자동 검사를 끝까지 통과하지 못해 코드가 정리한 곳 목록 (자동으로 고친 곳·뺀 카드·확인이 필요한 곳). 결과 화면 안내용';
