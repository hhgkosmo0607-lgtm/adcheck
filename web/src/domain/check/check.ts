import { ruleLabel } from "../shared/review-rules";
import type { TextFinding, TextReview, TextReviewInput } from "./types";

// 받은 글 검수: 요청 조립, 결과 읽기, 원문 강조, 글쓴이에게 보낼 수정 안내 조립.

/** 서버가 받는 글 길이 (넘으면 400) */
export const TEXT_MAX = 20000;

/** 요청 본문. 글이 비었거나 너무 길면 null (단추를 막는다) */
export function reviewInput(text: string, sponsored: boolean): TextReviewInput | null {
  return text.trim() && !tooLong(text) ? { text, sponsored } : null;
}
export function tooLong(text: string): boolean {
  return charCount(text) > TEXT_MAX;
}

/** 글자 수 (빈칸 포함, 코드 포인트 기준) */
export function charCount(text: string): number {
  return [...text].length;
}

type RawFinding = Partial<Record<keyof TextFinding, unknown>>;
const str = (v: unknown) => (typeof v === "string" && v.trim() ? v : null);

/** 서버 응답 읽기. findings가 없거나 null이면 빈 목록, 모르는 심각도는 확인 권장으로 본다 */
export function readReview(raw: unknown): TextReview {
  const r = raw as { passed?: unknown; findings?: unknown } | null | undefined;
  const findings = (Array.isArray(r?.findings) ? (r.findings as (RawFinding | null)[]) : []).flatMap((f): TextFinding[] => {
    if (!f) return [];
    return [{
      rule: str(f.rule) ?? "",
      severity: f.severity === "FAIL" ? "FAIL" : "CHECK",
      sentence: str(f.sentence), found: str(f.found), suggest: str(f.suggest), message: str(f.message),
    }];
  });
  return { passed: r?.passed === true, findings };
}

export function mustFix(finding: Pick<TextFinding, "severity">): boolean {
  return finding.severity === "FAIL";
}
export function severityLabel(finding: Pick<TextFinding, "severity">): { label: string; tone: "bad" | "warn" } {
  return mustFix(finding) ? { label: "고쳐야 함", tone: "bad" } : { label: "확인 권장", tone: "warn" };
}
/** 고쳐야 할 것이 앞, 확인 권장이 뒤. 같은 묶음 안의 순서는 그대로 */
export function orderedFindings(review: Pick<TextReview, "findings">): TextFinding[] {
  return [...review.findings.filter(mustFix), ...review.findings.filter(f => !mustFix(f))];
}

/** 결과 머리글: 통과/실패와 개수 */
export function reviewSummary(review: TextReview): { passed: boolean; title: string; detail: string } {
  const fails = review.findings.filter(mustFix).length;
  const checks = review.findings.length - fails;
  const parts = [fails > 0 && `고쳐야 할 곳 ${fails}개`, checks > 0 && `확인하면 좋은 곳 ${checks}개`].filter(Boolean);
  return {
    passed: review.passed,
    title: review.passed ? "검수를 통과했어요" : "고쳐야 할 곳이 있어요",
    detail: parts.length ? parts.join(" · ") : review.passed ? "걸린 곳이 없어요" : "어디가 걸렸는지는 받지 못했어요",
  };
}

/** 서버 설명 앞의 "이전 값입니다: "는 규칙 이름과 겹친다 (설명은 AI 재작성 지시에도 그대로 쓰여 서버에서는 남긴다) */
const RETIRED_PREFIX = "이전 값입니다: ";

/** 이유 한 줄: 규칙의 쉬운 이름 + 서버가 준 설명 */
export function findingReason(finding: Pick<TextFinding, "rule" | "message">): string {
  const label = ruleLabel(finding.rule);
  if (!finding.message) return label;
  const message = finding.rule === "RETIRED_VALUE" && finding.message.startsWith(RETIRED_PREFIX)
    ? finding.message.slice(RETIRED_PREFIX.length) : finding.message;
  return `${label}: ${message}`;
}

export interface Piece {
  text: string;
  hit: boolean;
}
/** 문장에서 걸린 말(found)을 강조할 수 있게 나눈다. 처음 나온 한 곳만. 없으면 문장 그대로 */
export function markFound(sentence: string, found: string | null | undefined): Piece[] {
  const at = found ? sentence.indexOf(found) : -1;
  if (!found || at < 0) return [{ text: sentence, hit: false }];
  return [
    { text: sentence.slice(0, at), hit: false },
    { text: found, hit: true },
    { text: sentence.slice(at + found.length), hit: false },
  ].filter(p => p.text !== "");
}

export interface Segment {
  text: string;
  /** 이 조각에 걸린 지적의 번호(orderedFindings 기준, 0부터). 걸리지 않았으면 null */
  finding: number | null;
  tone: "bad" | "warn" | null;
}
/**
 * 원문을 걸린 문장과 나머지로 나눈다 (원문에서 걸린 문장을 색으로 보여 주기 위해).
 * 문장을 원문에서 찾지 못하거나 이미 표시한 곳과 겹치면 그 지적은 원문에 표시하지 않는다.
 */
export function highlight(text: string, findings: readonly TextFinding[]): Segment[] {
  const spans: { start: number; end: number; finding: number }[] = [];
  findings.forEach((f, i) => {
    const sentence = f.sentence?.trim();
    if (!sentence) return;
    let from = 0;
    while (from <= text.length) {
      const start = text.indexOf(sentence, from);
      if (start < 0) return;
      const end = start + sentence.length;
      if (!spans.some(s => start < s.end && s.start < end)) {
        spans.push({ start, end, finding: i });
        return;
      }
      from = start + 1;
    }
  });
  spans.sort((a, b) => a.start - b.start);
  const out: Segment[] = [];
  let at = 0;
  for (const s of spans) {
    if (s.start > at) out.push({ text: text.slice(at, s.start), finding: null, tone: null });
    out.push({ text: text.slice(s.start, s.end), finding: s.finding, tone: mustFix(findings[s.finding]) ? "bad" : "warn" });
    at = s.end;
  }
  if (at < text.length) out.push({ text: text.slice(at), finding: null, tone: null });
  return out;
}

/**
 * "수정 안내 복사": 글쓴이에게 보낼 안내문.
 * 인사 한 줄 + 고칠 곳 번호 목록(걸린 문장 → 이유 → 바꿀 값) + 마무리. 지적이 없으면 null.
 */
export function fixGuide(review: Pick<TextReview, "findings">, productName?: string | null): string | null {
  const findings = orderedFindings(review);
  if (findings.length === 0) return null;
  const about = productName?.trim() ? `‘${productName.trim()}’ 글` : "글";
  const fails = findings.filter(mustFix).length;
  const ask = fails > 0 ? `아래 ${findings.length}곳을 고쳐 주시면 올릴 수 있어요.` : `올리기 전에 아래 ${findings.length}곳만 한 번 확인해 주세요.`;
  const items = findings.map((f, i) => {
    const lines = [
      `${i + 1}. ${f.sentence ? `“${f.sentence.trim()}”` : "글 전체"}`,
      `   - 이유: ${findingReason(f)}${mustFix(f) ? "" : " (확인 부탁드려요)"}`,
    ];
    if (f.found && f.suggest) lines.push(`   - 바꿀 값: ‘${f.found}’ → ‘${f.suggest}’`);
    else if (f.suggest) lines.push(`   - 바꿀 값: ‘${f.suggest}’`);
    else if (f.found) lines.push(`   - 걸린 말: ‘${f.found}’`);
    return lines.join("\n");
  });
  return [
    `안녕하세요. 보내 주신 ${about} 잘 받았어요. ${ask}`,
    items.join("\n\n"),
    "고친 글을 다시 보내 주시면 한 번 더 확인할게요. 감사합니다.",
  ].join("\n\n");
}
