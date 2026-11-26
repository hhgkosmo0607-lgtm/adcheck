// 손으로 적은 받은 글 검수 API 타입. 백엔드 규격이 나오면 생성 타입(api/schema.d.ts)으로 바꾼다.
// 근거: docs/store-flow.md 5·6장 (POST /api/products/{id}/text-reviews).

export interface TextReviewInput {
  text: string;
  /** 협찬·체험단 글이면 광고 표시 문구가 있는지도 본다 */
  sponsored: boolean;
}

export type TextSeverity = "FAIL" | "CHECK";

export interface TextFinding {
  rule: string;
  severity: TextSeverity;
  /** 걸린 문장. 글 전체에 대한 지적(광고 표시 없음 등)이면 없다 */
  sentence?: string | null;
  /** 문장 안에서 걸린 말 */
  found?: string | null;
  /** 바꿀 값 */
  suggest?: string | null;
  message?: string | null;
}

export interface TextReview {
  passed: boolean;
  findings: TextFinding[];
}
