import { blockAt, blockKey } from "./sections";
import type { Tone } from "./page";
import type { BlockPatch, PageFinding, PageView } from "./types";

// ── 검수 ──────────────────────────────────────────────────

// 규칙 이름은 받은 글 검수와 같이 쓰므로 shared에 둔다
export { ruleLabel } from "../shared/review-rules";

export function mustFix(finding: Pick<PageFinding, "severity">): boolean {
  return finding.severity === "FAIL";
}
export function severityLabel(finding: Pick<PageFinding, "severity">): { label: string; tone: Tone } {
  return mustFix(finding) ? { label: "고쳐야 함", tone: "bad" } : { label: "확인 권장", tone: "warn" };
}

export function findingsOf(page: Pick<PageView, "report">): PageFinding[] {
  return page.report?.findings ?? [];
}

/** 검수 상태 한눈에: 통과 여부, 고쳐야 할 곳·확인 권장 개수 */
export function reportCounts(page: Pick<PageView, "report">): { passed: boolean; fails: number; checks: number } {
  const findings = findingsOf(page);
  const fails = findings.filter(mustFix).length;
  return { passed: canExport(page), fails, checks: findings.length - fails };
}

/** 좁은 화면에서 검수표로 가기 전에 보여 줄 한 줄 */
export function reviewLinkLabel({ passed, fails, checks }: ReturnType<typeof reportCounts>): string {
  const result = passed ? "검수 통과" : fails ? `고칠 곳 ${fails}개` : "검수 실패";
  return `${result}${checks ? ` · 확인 권장 ${checks}개` : ""} · 검수표 보기`;
}

/** 블록에 걸린 지적 (본문에서 그 문장 바로 아래에 보인다). 고쳐야 할 것이 앞 */
export function blockFindings(page: Pick<PageView, "report">, sectionIndex: number, blockIndex: number): PageFinding[] {
  const hits = findingsOf(page).filter(f => f.sectionIndex === sectionIndex && f.blockIndex === blockIndex);
  return [...hits.filter(mustFix), ...hits.filter(f => !mustFix(f))];
}

/** "고칠 곳 보기"가 데려갈 곳: 고쳐야 할 첫 지적의 본문 이름표. 본문에 없으면 null (검수표로 간다) */
export function firstFixTarget(page: Pick<PageView, "sections" | "report">): string | null {
  for (const finding of findingsOf(page)) {
    if (!mustFix(finding)) continue;
    const target = findingTarget(page, finding);
    if (target) return target;
  }
  return null;
}

/** 검수표 머리글: 통과/실패와 개수 */
export function reportSummary(page: Pick<PageView, "report">): { passed: boolean; title: string; detail: string } {
  const { passed, fails, checks } = reportCounts(page);
  const parts = [fails > 0 && `고쳐야 할 곳 ${fails}개`, checks > 0 && `확인하면 좋은 곳 ${checks}개`].filter(Boolean);
  return {
    passed,
    title: passed ? "검수를 통과했어요" : "검수에서 실패한 항목이 있어요",
    detail: parts.length ? parts.join(" · ") : "걸린 곳이 없어요",
  };
}

/** 블록에 걸린 지적 중 가장 무거운 것 (본문 표시용). 없으면 null */
export function blockSeverity(page: Pick<PageView, "report">, sectionIndex: number, blockIndex: number): Tone | null {
  const hits = findingsOf(page).filter(f => f.sectionIndex === sectionIndex && f.blockIndex === blockIndex);
  if (hits.length === 0) return null;
  return hits.some(mustFix) ? "bad" : "warn";
}

/** 지적이 가리키는 곳이 본문에 있으면 그 이름표, 없으면 null ("본문에서 보기"를 숨긴다) */
export function findingTarget(page: Pick<PageView, "sections">, finding: PageFinding): string | null {
  const { sectionIndex, blockIndex } = finding;
  // 서버는 제목 지적을 sectionIndex -1, 구역 전체 지적을 blockIndex -1로 보낸다
  if (sectionIndex == null || sectionIndex < 0 || !page.sections?.[sectionIndex]) return null;
  if (blockIndex == null || blockIndex < 0) return blockKey(sectionIndex, null);
  return blockAt(page, sectionIndex, blockIndex) ? blockKey(sectionIndex, blockIndex) : null;
}

/** 받침에 맞춰 "(으)로"를 고른다. 한글·숫자로 끝나지 않으면(%, ml 등) "(으)로" 그대로 */
export function roParticle(word: string): string {
  const last = word.trim().slice(-1);
  const code = last.charCodeAt(0);
  if (code >= 0xac00 && code <= 0xd7a3) {
    const jong = (code - 0xac00) % 28;
    return jong === 0 || jong === 8 ? "로" : "으로";
  }
  // 숫자는 읽는 소리의 받침을 따른다 (1·7·8은 ㄹ 받침, 2·4·5·9는 받침 없음)
  if (/[0-9]/.test(last)) return "24579178".includes(last) ? "로" : "으로";
  return "(으)로";
}
export function fixLabel(suggest: string): string {
  return `‘${suggest}’${roParticle(suggest)} 고치기`;
}

/** 글에서 틀린 낱말(found)을 바꿀 값(suggest)으로 바꾼다. 처음 나온 한 곳만. 없으면 null */
export function applySuggestion(text: string, found: string | null | undefined, suggest: string | null | undefined): string | null {
  if (!found || suggest == null || suggest === "") return null;
  const at = text.indexOf(found);
  if (at < 0) return null;
  return text.slice(0, at) + suggest + text.slice(at + found.length);
}

/** "…(으)로 고치기"로 보낼 PATCH 본문. 고칠 수 없으면 null (단추를 숨긴다) */
export function suggestionPatch(page: Pick<PageView, "sections">, finding: PageFinding): BlockPatch | null {
  const { sectionIndex, blockIndex } = finding;
  if (sectionIndex == null || blockIndex == null) return null;
  const block = blockAt(page, sectionIndex, blockIndex);
  if (!block) return null;
  const text = applySuggestion(block.text, finding.found, finding.suggest);
  return text == null || text === block.text ? null : { sectionIndex, blockIndex, text };
}

/** 고친 글 PATCH 본문. 바뀐 게 없거나 비었으면 null */
export function editPatch(page: Pick<PageView, "sections">, sectionIndex: number, blockIndex: number, draft: string): BlockPatch | null {
  const block = blockAt(page, sectionIndex, blockIndex);
  const text = draft.trim();
  if (!block || !text || text === block.text) return null;
  return { sectionIndex, blockIndex, text };
}

/** 검수를 통과해야 내보낼 수 있다 */
export function canExport(page: Pick<PageView, "report">): boolean {
  return page.report?.passed === true;
}
