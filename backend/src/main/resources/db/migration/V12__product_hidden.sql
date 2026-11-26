-- 제품 삭제: 지난 광고·게시 기록은 남기고 제품 목록에서만 숨긴다 (진짜로 지우면 요청·결과물까지 같이 지워진다)
alter table products add column hidden_at timestamptz;
