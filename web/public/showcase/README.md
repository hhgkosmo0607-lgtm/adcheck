# showcase — 홈 광고 띠

가상 브랜드 하루공방·포근·결·모아의 완성 광고 15장이다. 생활용품 3장·패션 5장·화장품 4장·앱 3장으로 구성한다. 사진은 [examples/photos](../examples/photos/README.md)의 무료 로컬 사진만 쓴다. 사양·문구는 가상 예시다.

목록과 순서는 `web/src/domain/home/showcase.ts`가 정한다. 이미지 파일명은 기존 주소를 유지한다. 다시 그릴 때는 현재 렌더러를 쓰며, 운영 AI는 Gemini다.

`ExamplesRefreshTest`가 이 목록을 읽어 현재 렌더러로 그림을 덮어쓴다. [생성 명령](../examples/README.md)은 장르 예시도 함께 만든다. 화면에서는 가상 브랜드·예시 표시를 유지한다.
