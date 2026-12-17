# platform/storage — 파일 저장소

사진·로고·카드 이미지를 비공개로 저장하고, 화면·인스타에는 **만료 시각과 서명이 붙은 주소**로만 내준다.

## 주요 파일

| 파일 | 역할 |
| --- | --- |
| `FileStorage.java` | 저장소 인터페이스 (경로는 `{userId}/...`). `deleteAll(prefix)`는 계정 삭제 때 그 사용자 폴더를 통째로 지운다 (저장소 전체는 못 지움) |
| `LocalFileStorage.java` | 로컬 개발용 (디스크) |
| `SupabaseFileStorage.java` | Supabase Storage 비공개 버킷 |
| `StorageConfig.java` | `adcheck.storage.type`(local / supabase)으로 고르기. 빈 값은 local, 그 밖의 값(앞뒤 공백 포함)은 조용히 로컬로 떨어지지 않고 시작을 멈춘다 (`StorageConfigTest`). 빈 `STORAGE_BUCKET`은 기본 버킷 `adcheck` |
| `SignedUrls.java` | 서명 주소 만들기·검증. 브라우저용(`browser-base-url`)과 인스타용(`public-base-url`) 주소 |
| `ImageBaseUrl.java` | 요청 호스트를 비교해서 화면용 주소 선택. 요청 읽기도 이 클래스 안에서만 한다 |
| `PublicFileController.java` | `GET /api/public/files/**` 서명이 맞을 때만 파일을 준다 |

## 규칙·주의

- 인스타는 카드 이미지를 인터넷에서 직접 가져가므로 `public-base-url`은 외부에서 열려야 한다 (로컬은 ngrok)
- 화면은 요청 호스트가 공개 호스트와 같으면 `public-base-url`, 그 밖이나 요청이 없으면 `browser-base-url`을 쓴다. `X-Forwarded-Host`가 있으면 첫 호스트를 우선하고, 비교할 때 포트·대소문자는 무시한다. 서명은 그대로 `path|exp`만 쓴다.
- 파일 경로 맨 앞은 항상 사용자 ID (다른 사용자 파일과 섞이지 않게)
- 테스트는 항상 로컬 저장소(`build/test-storage`)를 쓴다. 이 컴퓨터의 `backend/.env`에 Supabase 저장소가 있어도 (`platform/config/TestSettingsTest`)

## 테스트

- `platform/storage/SignedUrlsTest` 공개·로컬·요청 없음·프록시·배포 설정의 주소 선택, 서명 검증·변조·만료 거절
- `platform/storage/FileStorageDeleteAllTest` 로컬은 그 폴더만 지움, Supabase는 하위 폴더까지 목록을 읽고 한 번에 지움, 저장소 전체는 거절

`StoredDeletedFiles.java`: `DeletedFiles` 구현. DB 삭제가 끝난 뒤 브랜드·제품·결과물 폴더를 `FileStorage.deleteAll`로 정리한다. 한 폴더가 실패해도 경로·예외 종류만 로그에 남기고 다른 폴더를 계속 지운다. 테스트: `BrandAdDeleteTest`.

상세페이지 이미지(`{userId}/pages/{pageId}/detail-NN.jpg`)도 카드 이미지와 같이 비공개로 저장하고 서명 주소로 내준다 (`page/adapter/out/storage/StoredPageFiles`).

자료 문서 원본(`{userId}/products/{productId}/documents/{문서 ID}.{확장자}`)도 비공개로 저장한다. 서명 주소는 만들지 않는다 (`catalog/adapter/out/files/StoredDocumentFiles`).
