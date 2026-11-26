/**
 * 홈 화면 광고 띠에 흘러가는 카드 이미지 (4:5).
 * 브랜드는 가상(하루공방·포근·결·모아), 사진은 Pexels 무료 라이선스.
 * ExamplesRefreshTest가 현재 렌더러로 다시 만든다. 파일명은 기존 주소를 유지한다.
 * - examples/: 광고 만들기의 장르 예시와 같은 카드 (ui/ad-create/genre-examples)
 * - showcase/: 띠에만 쓰는 카드
 * 줄마다 장르를 섞어 같은 장르가 붙어 나오지 않게 했다 (띠는 목록을 두 번 이어 돌므로 끝과 처음도 다르게).
 * 나중에 게시 동의한 실제 광고로 바꿀 때는 이 목록 대신 API에서 받은 카드 이미지 주소를 넣으면 된다.
 */
export const SHOWCASE_ROWS: string[][] = [
  [
    "/showcase/04-claude-fashion-1.jpg",
    "/showcase/09-haiku-beauty-1.jpg",
    "/showcase/01-claude-goods-1.jpg",
    "/showcase/14-haiku-app-1.jpg",
    "/examples/fashion/1.jpg",
    "/examples/beauty/1.jpg",
    "/examples/goods/1.jpg",
    "/examples/app/1.jpg",
  ],
  [
    "/showcase/05-claude-fashion-3.jpg",
    "/showcase/10-haiku-beauty-4.jpg",
    "/showcase/02-haiku-goods-3.jpg",
    "/showcase/16-haiku-app-5.jpg",
    "/examples/fashion/2.jpg",
    "/examples/beauty/2.jpg",
    "/examples/goods/2.jpg",
    "/examples/app/2.jpg",
    "/showcase/06-claude-fashion-4.jpg",
    "/showcase/11-haiku-beauty-6.jpg",
  ],
  [
    "/showcase/03-haiku-goods-6.jpg",
    "/showcase/17-claude-app-3.jpg",
    "/examples/fashion/3.jpg",
    "/examples/beauty/3.jpg",
    "/examples/goods/3.jpg",
    "/examples/app/3.jpg",
    "/showcase/07-haiku-fashion-3.jpg",
    "/showcase/12-claude-beauty-6.jpg",
    "/showcase/08-haiku-fashion-7.jpg",
  ],
];
