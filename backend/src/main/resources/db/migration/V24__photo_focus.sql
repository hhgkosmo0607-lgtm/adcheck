alter table assets add column focus jsonb;

comment on column assets.focus is '사진 주 피사체 위치 박스 (왼쪽 위 기준 x·y·w·h, 0~1 비율, 모르면 null)';
