# shared/domain/number — 숫자 읽기

글에 적힌 숫자(돈·%·규격 수치·개수)를 값과 기본 단위로 읽는다. 글 검수(`page.domain`의 사실 잠금·규칙 검수)와 사실 값 비교(`catalog.domain.FactClashes`)가 함께 쓴다.
원래 `page.domain`에 있었는데, catalog가 page를 볼 수 없어(구조 규칙 A4) 여기로 올렸다.

| 파일 | 역할 |
| --- | --- |
| `NumberReader.java` | 숫자 읽기 인터페이스. `read`(글에 나온 순서대로), `checked`(사실과 대조할 숫자만), `values`(같은 값인지 비교하는 열쇠 모음). `Reading`은 값·기본 단위·글에 적힌 그대로·위치 |
| `KoreanNumbers.java` | 한국어 구현. 정규식 다섯 개(두 덩이 금액 "3만 5천 원"·금액·퍼센트·규격 수치·개수)를 차례로 대고 값과 기본 단위로 바꾼다 (1.2L = 1,200ml). 돈·%·규격 수치는 늘 대조하고 개수는 10 이상만. 날짜·"20대"·"원단"은 읽지 않는다 |

자바 표준만 쓴다. 언어를 더하면 `NumberReader` 구현을 하나 더 만든다 (page는 `PageLanguage.of(locale)`에서 고른다).

테스트: `shared/domain/number/KoreanNumbersTest`.
