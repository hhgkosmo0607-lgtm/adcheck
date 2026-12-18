# db/migration — DB 마이그레이션

Flyway가 서버 시작 때 순서대로 적용한다. 이미 적용된 파일은 고치지 않고 **새 번호 파일**을 만든다. 표 정의는 [`docs/산출물/05.데이터베이스 정의서`](../../../../../../docs/산출물).

## 주요 파일

| 파일 | 역할 |
| --- | --- |
| `V37__multi_server_safety.sql` | 서버 여러 대 (docs/deploy.md 7장): 작업을 가져간 서버와 표(`jobs.owner`, `jobs.claim_token`), 실패 뒤처리 한 때(`jobs.failure_handled_at`, 이미 실패한 작업은 적용 때 채우되 만드는 중으로 남은 글의 마지막 작업은 비워 둠. 새 작업은 채워진 채로 넣고 실패를 적을 때 비움), 사진 분석을 가져간 표와 때(`assets.analysis_claim`, `analysis_claimed_at`), AI 전에 잡아 둔 크레딧의 기한(`credit_spends.held_until`)과 부분 인덱스 둘, 칸 설명. 새 표는 없다. 옛 버전 일꾼을 멈춘 뒤 올린다 |
| `V36__close_direct_access.sql` | Supabase Data API로 직접 붙는 길 닫기. 우리 표(V1~V35가 만든 28개, 파일에 이름을 적음)만 다룬다: anon·authenticated 정책 지우기(V2·V4·V5·V15·V17·V30·V32·V34가 만든 것), RLS 켜기, 두 역할이 있으면 그 표와 그 표가 가진 시퀀스의 권한 거두기, 실행 역할이 이 스키마에 앞으로 만들 표·시퀀스의 기본 권한 거두기. 같은 스키마의 남의 표와 함수 권한은 건드리지 않는다. 역할이 없는 DB(내장 PostgreSQL)에서도 돈다. `flyway_schema_history`는 docs/deploy.md의 SQL로 한다. 표를 더하는 마이그레이션은 RLS를 스스로 켜고, 두 역할에 정책·권한을 만들지 않는다 (`flow/SupabaseDirectAccessTest`) |
| `V32__store_flow.sql` | 자료 문서 표(`product_documents`: 이름·저장 경로·상태·단계·못 읽은 쪽 수, RLS·설명), 사실의 상태·출처 칸(`brand_facts.status`·`source_kind`·`source_name`·`source_locator`·`quote`·`document_id`·`replaced_by`), 브랜드의 필수 고지(`brands.required_notices`), `jobs`·`pages.options` 설명 고침 |
| `V30__pages.sql` | 블로그 글·상세페이지(`pages`: 종류·언어·상태·단계·제목·옵션·초안·검수 결과·뺀 글·이미지 경로), RLS 정책, 표·칸 설명. 제품·브랜드·회원을 지우면 함께 지워진다. `jobs.kind`·`payload`·`progress` 설명에 PAGE 작업을 더함 |
| `V29__ai_connect.sql` | oauth_states.code_verifier와 주석, AI 연결 CONNECTED·NEEDS_ATTENTION 상태 설명 |
| `V1__init.sql` | 테이블 전체 (설계서 13장) + 모델 설정표 첫 배정 |
| `V2__rls.sql` | RLS 이중 안전장치 (Supabase에서만 정책) |
| `V3__posts_one_active.sql` | 같은 결과물 중복 게시 방지 |
| `V4__user_consents.sql` | 가입 동의 기록 |
| `V5__products.sql` | 브랜드 → 제품 구조 변경 |
| `V6__photo_plan.sql` | 사진 고르기 결과 |
| `V7__content_origin.sql` | 버전이 생긴 방법 |
| `V8__product_target.sql` | 제품별 타깃 |
| `V9__quick_mode.sql` | 장점 찾기 모델, 자동 게시 |
| `V10__product_genre.sql` | 제품별 장르 |
| `V11__card_design.sql` | AI 카드 디자인 저장(`contents.design`), 모델 설정표에 DESIGN 단계 |
| `V12__product_hidden.sql` | 제품 삭제: 목록에서만 숨기는 시각(`products.hidden_at`). 지난 광고·게시 기록은 남긴다 |
| `V13__content_origin_photo.sql` | 버전이 생긴 방법에 카드 사진 바꿈(`PHOTO`) 추가 |
| `V14__oauth_return_to.sql` | 인스타 연결이 끝난 뒤 돌아갈 곳(`oauth_states.return_to`: WEB·APP) |
| `V16__one_active_generate.sql` | 같은 요청의 대기·실행 중 제작 작업을 하나로 제한 |
| `V19__product_specs.sql` | 제품 상세 정보(`products.specs` jsonb, 기본 빈 목록 `[]`): 항목·내용 줄. 혼합형 상세 카드가 입력 그대로 그린다 |
| `V15__devices.sql` | 폰 알림을 받을 기기(`devices`: FCM 토큰·플랫폼), RLS 정책 |
| `V20__photo_order.sql` | 제품 사진 순서(`assets.sort_order`, 기본 0). 맨 앞이 대표. 기존 사진은 제품마다 올린 순서(created_at)로 0, 1, 2 … |
| `V21__photo_kind_models.sql` | 사진 종류 붙이기 PHOTO_KIND의 등급별 기본 모델을 PHOTO 설정에서 복사 |
| `V27__photo_analysis.sql` | 사진 분석 상태(`assets.analysis_status`: PENDING·AI·USER), 기존 사진은 AI, 대기 조회 인덱스와 칸 설명 |
| `V24__photo_focus.sql` | 사진 주 피사체 박스(`assets.focus` jsonb, null 허용)와 칸 설명. 기존 사진은 null |
| `V25__content_notices.sql` | 결과물의 코드가 정리한 곳 목록(`contents.notices` jsonb, 기본 빈 목록)과 칸 설명 |
| `V31__ai_routing.sql` | 단계별 AI 경로: 모델 설정표의 제공자·예비 제공자 칸과 등급 GVC 경로표, 호출 기록의 제공자·캐시 토큰 칸 |
| `V23__comments.sql` | 업무 표 22개·칸 202개의 한국어 설명 (`flyway_schema_history` 제외) |

## 규칙·주의

- 모든 사용자 데이터 테이블에 `user_id`와 RLS 정책
- 파일 이름: `V{번호}__{내용}.sql`
- 새 표·칸에는 같은 마이그레이션에서 `comment on`을 단다. `DbCommentsTest`가 내장 PostgreSQL의 모든 업무 표·칸에 설명이 있는지 확인한다.

V16 적용 전에 같은 사용자·요청에 진행 중인 GENERATE 작업이 중복되어 있으면 인덱스 생성이 실패한다. 기존 데이터를 임의로 지우거나 작업 상태를 바꾸지 않는다.

## AI 사용량

`V17__ai_usage.sql`은 사용자별 호출 기록부와 (user_id, request_id) 인덱스·RLS를 더한다. 요청·결과물·제품 삭제 시 연결만 null로 두고, 회원 탈퇴 때 기록을 함께 지운다.

`V18__review_models.sql`: 후기 찾기 REVIEWS의 등급별 기본 모델을 FACTS 설정에서 복사한다. 기존 마이그레이션은 바꾸지 않는다.

`V22__spec_models.sql`: 상세 후보 SPECS의 기본 모델을 FACTS에서 복사한다.

`V26__brand_last_used.sql`은 브랜드의 최근 광고 요청 시각(`brands.last_used_at`, null 허용)과 칸 설명을 둔다. 기존 요청의 사용자·브랜드별 최근 시각으로 채우며, 사용한 적이 없는 브랜드는 null이다.

`V28__delete_cascade.sql`: `examples.content_id`를 ON DELETE CASCADE로 바꾸고 `oauth_states.brand_id`에 ON DELETE CASCADE 외래키를 둔다. 존재하지 않는 옛 OAuth 브랜드 연결은 null로 비운다. `jobs.request_id`는 ON DELETE SET NULL로 바꿔 끝난 작업을 남긴다(하루 제작 한도를 작업 수로 셈). `ai_usage`의 광고·결과물·제품 연결은 ON DELETE SET NULL로 유지한다.

`V30__pages.sql`은 `jobs` 표의 구조를 바꾸지 않는다. `jobs.kind`에는 제약이 없어 PAGE를 그대로 쓸 수 있고, PAGE 작업은 `request_id`가 null이라 V16의 부분 유일 인덱스(GENERATE 전용)에 걸리지 않는다. `ai_usage`도 바꾸지 않았다: 글 제작 호출은 `request_id`·`content_id` 없이 `product_id`만 적는다.

## 단계별 AI 경로

`V31__ai_routing.sql`: `model_config`에 `provider`·`fallback_provider` 칸(ANTHROPIC·OPENAI·GPU, 기존 줄은 null)을 더하고 등급 `GVC`의 경로표 11줄을 넣는다 (`LLM_PROVIDER=routed`일 때만 읽는다. 모델 칸이 빈 글자면 그 제공자의 기본 모델). `ai_usage`에는 `provider`·`cache_read_tokens` 칸(예전 기록은 null)과 제공자별 지출 합을 읽는 부분 인덱스를 더한다. 새 칸에는 `comment on`을 달았고 `model_config.tier`·`model`의 설명도 고쳤다. 설계는 [docs/ai-routing.md](../../../../../../docs/ai-routing.md).

## 내 저장소 흐름

`V32__store_flow.sql` (설계: [docs/store-flow.md](../../../../../../docs/store-flow.md)): 기존 사실은 `status = CONFIRMED`·`source_kind = MANUAL`로 채워진다. `brand_facts.document_id`는 on delete cascade라 문서를 지우면 그 문서에서 온 사실(확정한 것 포함)이 함께 지워지고, `replaced_by`는 on delete set null이라 대신한 사실이 지워져도 이전 값은 남는다. `product_documents`는 회원·브랜드·제품을 지우면 함께 지워진다. `jobs.kind`에는 제약이 없어 DOCUMENT를 그대로 쓴다 (`request_id` 없음).
