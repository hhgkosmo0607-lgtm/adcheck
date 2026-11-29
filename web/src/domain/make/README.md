# domain/make — 만들기 3단계

① 제품 고르기 → ② 내용 구성 → ③ 결과물. 설계: [docs/store-flow.md](../../../../docs/store-flow.md) 1·4·6장.

| 파일 | 하는 일 |
| --- | --- |
| `make.ts` | 결과물 종류(인스타 광고·블로그 글·상세페이지)와 라벨, 선택 상태(`Composition`: 처음에는 사실·고지 모두 체크), 체크 켜고 끄기, 만들 수 없는 이유, 블로그·상세 요청 본문(`pageRequests`: 종류마다 하나, 사실을 일부만 골랐을 때만 `factCodes`, 고른 고지가 있을 때만 `notices`, 상세페이지에만 업종별 구성 `category`), 상세페이지 구성(선택지의 이름·설명은 서버 `GET /api/pages/categories`가 보낸다. 여기는 되살릴 때 알아볼 종류만 둔다. 처음 값은 서버가 제품 상세에 보내는 `detailCategory`. 장르→구성 기준은 서버의 `Genre` 한 곳에만 있다), 요약, 단계 표시(앞 단계로만 돌아감), 결과 주소 쓰기·읽기(`/make/result?product=&ids=a,b&ad=1&failed=`), 탭의 id 바꾸기·빼기 |
| `make.test.ts` | 위 계산의 경계 검사 |

- 인스타 광고는 요청하지 않고 기존 광고 제작 흐름(`/new?product=`)으로 넘긴다 (`adHref`).
- 결과물 종류 값의 비교는 이 폴더에서만 한다. React·브라우저·생성 타입을 쓰지 않는다. `cd web && npm test`
