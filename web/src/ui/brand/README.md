# ui/brand — 브랜드 (서버의 브랜드)

화면에서는 "브랜드"라고 부른다. 계정에 브랜드가 없으면 `application/shared/use-shop.ts`가 "내 브랜드"를 만든다.

## 주요 파일

| 파일 | 역할 |
| --- | --- |
| `shop-settings.tsx` | 브랜드 하나의 설정: 기본 정보(아래 폼)·로고·인스타그램 연결·브랜드 삭제. `/shop`과 `/brands/{id}`가 같이 쓴다 |
| `brand-form.tsx` | 브랜드 이름·타깃·말투(글의 느낌, 존댓말, 이모지)·쓰지 않을 표현·필수 고지(줄 더하기·지우기, 10줄)·대표 색을 한 번에 저장. 서버가 필수 고지 칸을 아직 돌려주지 않으면 "다른 칸은 저장했어요…"로 알린다 |
| `logo-uploader.tsx` | 로고 올리기·삭제 |
| `instagram-panel.tsx` | 인스타 연결·다시 연결·해제, 계정 성격, 자동 게시 켜기 |
| `brand-onboarding.tsx` | 브랜드를 하나 더 만들 때 이름 받기 (`/brands`, 브랜드 없이 `/new`에 왔을 때) |
| `brand-products.tsx` | 브랜드의 제품 목록과 "제품 추가" (`/brands`에서만 쓴다. 메뉴의 내 저장소는 `ui/product/store-page.tsx`) |

API 호출은 `application/repositories.tsx`의 `useRepositories()`로만 한다. 화면에서 HTTP·Supabase 구현을 직접 가져오지 않는다.

## 주소별 화면

| 파일 | 하는 일 |
| --- | --- |
| `shop-settings-page.tsx` | `/shop` 브랜드 설정: 지금 브랜드의 설정. 브랜드가 여러 개면 위에서 고른다 (고른 브랜드는 저장소·만들기에도 쓰인다) |
| `brand-settings-page.tsx` | 예전 주소 `/brands/{id}`: 그 브랜드의 설정 (같은 `ShopSettings`) |
| `brands-page.tsx` | 예전 주소 `/brands`: 브랜드마다 제품 목록, 새 브랜드 만들기. 메뉴에서는 빠졌다 |
| `instagram-connected-page.tsx` | 인스타 연결 결과 화면 |

`instagram-panel.tsx`는 연결 주소로 이동할 때 browser 포트를 쓴다. `logo-uploader.tsx`는 한 장 15MB·자동 축소 안내와 투명 PNG 권장을 보인다.
