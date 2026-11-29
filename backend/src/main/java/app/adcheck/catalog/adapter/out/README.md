# catalog/adapter/out — 구현 연결

| 폴더 | 역할 |
| --- | --- |
| [persistence](persistence) | UserScopedJdbc 저장소 |
| [files](files) | platform 파일 저장과 임시 주소 |
| [web](web) | 판매 페이지 읽기 |
| [ai](ai) | 장점 지시문·AI 답 해석 |
| [photo](photo) | AI 입력 사진 읽기·줄이기 |

application의 포트를 구현한다. adapter/in을 부르지 않는다.

`document/`: 문서 파일에서 쪽별 글 뽑기 (PDF·DOCX·PPTX·XLSX·TXT·MD). `files/StoredDocumentFiles`: 문서 원본 저장. `persistence/DocumentRepository`: 문서 표. `ai/DocumentFactExtractor`: 문서에서 사실 후보 뽑기.
