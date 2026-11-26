-- 인스타 연결이 끝난 뒤 돌아갈 곳: WEB(화면 주소) / APP(앱 주소, 서버 설정 briefly.instagram.app-return-url)
-- 요청에서 주소를 받지 않고 둘 중 하나만 고르게 해서, 아무 주소로나 돌려보낼 수 없게 한다
alter table oauth_states add column return_to text not null default 'WEB'
    check (return_to in ('WEB', 'APP'));
