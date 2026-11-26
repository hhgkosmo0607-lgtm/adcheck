# api — 자동 생성 타입

백엔드 OpenAPI 문서로 만든 TypeScript 타입. **손으로 고치지 않는다.**

```bash
cd web && npm run gen:api   # 자바 규격 → openapi.json → schema.d.ts
```

백엔드 API나 `contract` 규격을 바꾸면 다시 만든다.

- 장르 응답의 `evidenceOptions`와 제품 요약의 `genre`를 웹·앱에서 함께 쓴다.

`Look.creativeChoice`는 버전·방향·좋은 특징·배치를 포함한다.

광고 예시 방향 COMPARISON·REVIEW·OFFER와 선택 자료 CreativeEvidence/Comparison/Item/Review/Offer의 규격은 백엔드에서 다시 내보낸다. 기존 요청의 자료 필드는 생략 가능하다.

## AI 사용량

`openapi.json`·`schema.d.ts`는 본인 사용량 조회(`/api/me/ai-usage`, AiUsageRow)를 포함한다. 사용량 화면은 없다.

## 서버 규격 대조가 필요한 곳

`openapi.json`에는 다음 규격이 있으며, `schema.d.ts`는 이 파일에서 생성한다. 서버의 정식 내보내기 결과와 대조가 필요하다. 제한 없는 환경에서 `npm run gen:api`를 실행한다.

- 본인 사용량 조회(`/api/me/ai-usage`, AiUsageRow)
- 혼합형 MIXED·SCENE(CardCopy.role)·AdExtras·Look.extras·ReviewSuggestion·POST /api/products/{id}/review-suggestions
- 판매 상세 후보 API SpecSuggestions
- `DELETE /api/brands/{id}`·`DELETE /api/requests/{id}`(UUID 경로 인자, 204 빈 응답)
- `Look.cardStyle`(AUTO·CLEAN·PREMIUM·BOLD·CASUAL·EMOTIONAL)과 `Design.cardStyle`(브랜드에 기억한 문자열)

`CopyNotice.kind`는 FIXED·DROPPED·CHECK·STYLE이다. STYLE은 문구 품질 안내이며 자동 게시를 막지 않는다.

AI 연결은 `/api/ai-connections`, `/api/ai-connections/openrouter/connect`, `/api/ai-connections/openrouter`, 공개 콜백을 제공한다. `AiConnection` 응답은 provider·status·keyLast4·connectedAt·lastUsedAt만 포함한다.
