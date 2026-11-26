# photos — 광고 예시용 무료 실물 사진

Pexels 무료 사진으로 만든 새 광고 예시의 원본이다. AI로 사진을 생성하지 않았다. 미리보기 문구·브랜드는 가상이며 사진 속 제품의 실제 브랜드·성분·효능을 뜻하지 않는다. 앱 사진은 사용 환경 사진으로, 가상 서비스의 실제 화면이 아니다.

라이선스: [Pexels License](https://www.pexels.com/license/). 무료 개인·상업 사용과 수정이 가능하다. 사진 속 사람·브랜드의 보증을 암시하지 않으며 원본 사진 자체를 상품으로 재판매하지 않는다.

## 출처

| 파일 | 사진 원문 |
| --- | --- |
| `goods-1.jpg` | [Pexels 6312177](https://www.pexels.com/photo/6312177/) |
| `goods-2.jpg` | [Pexels 6312175](https://www.pexels.com/photo/6312175/) |
| `goods-3.jpg` | [Pexels 6312237](https://www.pexels.com/photo/6312237/) |
| `fashion-1.jpg` | [Pexels 14641423](https://www.pexels.com/photo/14641423/) |
| `fashion-2.jpg` | [Pexels 14641424](https://www.pexels.com/photo/14641424/) |
| `fashion-3.jpg` | [Pexels 14641430](https://www.pexels.com/photo/14641430/) |
| `beauty-1.jpg` | [Pexels 8101511](https://www.pexels.com/photo/8101511/) |
| `beauty-2.jpg` | [Pexels 8101512](https://www.pexels.com/photo/8101512/) |
| `beauty-3.jpg` | [Pexels 8101523](https://www.pexels.com/photo/8101523/) |
| `app-1.jpg` | [Pexels 11288110](https://www.pexels.com/photo/11288110/) |
| `app-2.jpg` | [Pexels 15549074](https://www.pexels.com/photo/15549074/) |
| `app-3.jpg` | [Pexels 8373964](https://www.pexels.com/photo/8373964/) |

## 사용하는 곳

- `web/src/domain/ad-create/ad-example-data.ts`: 장르별 사진·가상 브랜드·구성별 문구.
- `web/src/ui/ad-create/ad-example-cards.tsx`: 무료 사진을 카드 전체 또는 64% 사진 칸에 넣고 예시 문구를 배치한다.
- `ExamplesRefreshTest`: 이 폴더의 로컬 사진으로 장르별 완성 광고와 홈 쇼케이스를 현재 렌더러로 다시 만든다. 실행 명령은 [상위 README](../README.md)에 있다.
- 원본 비율을 저장하고 화면에서 잘라 보인다. 앱 사진은 가상 서비스의 실제 화면이 아닌 사용 환경 사진이다.
