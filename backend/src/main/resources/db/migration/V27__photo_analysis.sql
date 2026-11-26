alter table assets add column analysis_status text not null default 'AI'
    check (analysis_status in ('PENDING', 'AI', 'USER'));
comment on column assets.analysis_status is '사진 분석 상태: PENDING 분석 전, AI 분석 완료(실패 포함), USER 사용자가 정함';
create index assets_pending_analysis_idx on assets(created_at) where analysis_status = 'PENDING';
