# application — 광고 흐름

| 폴더 | 하는 일 |
| --- | --- |
| [request](request) | CreateAd·AnswerQuestions·Regenerate와 작업 등록 |
| [generate](generate) | GenerateAd: 기획·카피·검수·사진·렌더링·저장·자동 게시·알림 |
| [content](content) | EditCopy·RewriteCard·SwapPhoto·RestoreVersion·ConfirmKnowledge·PhotoChoices |
| [query](query) | AdQueries: 목록·상세·버전, PublishableAdsQuery: 게시용 조회 |
| [write](write) | 카피 제작·검수·부분 수정 |
| [photo](photo) | 사진 선택·준비 |
| [paint](paint) | 디자인·그리기·기본 틀 대체 |
| [port](port) | 저장·재료·게시·알림·AI·사진·파일 계약 |
| [api](api) | PublishableAds: 다른 모듈에 공개하는 조회 계약 |

스프링·JSON·platform을 쓰지 않는다. 하루 한도 등 설정은 생성자 인자로 받는다. 작업 payload의 JSON은 작업 어댑터가 맡고 시계·ID·작업 상태는 shared 포트로 받는다.
