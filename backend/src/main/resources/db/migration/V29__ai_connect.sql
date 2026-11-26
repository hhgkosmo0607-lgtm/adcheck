alter table oauth_states add column code_verifier text;
comment on column oauth_states.code_verifier is 'OpenRouter PKCE 검증값. 연결 완료·취소·만료 시 삭제';
comment on column ai_connections.status is 'AI 연결 상태: CONNECTED(사용 가능), NEEDS_ATTENTION(인증 또는 크레딧 확인 필요)';
