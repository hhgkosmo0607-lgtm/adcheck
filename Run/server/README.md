# Run/server — 서버(운영)에서 실행하는 것

운영 배포는 컨테이너 두 개(`backend/Dockerfile`, `web/Dockerfile`)와 환경 변수로 한다. 업체에 묶인 스크립트는 두지 않는다.
순서·환경 변수·확인·되돌리기·백업은 [docs/deploy.md](../../docs/deploy.md) 한 곳에 있다. 로컬 실행은 [Run/local](../local/README.md).
