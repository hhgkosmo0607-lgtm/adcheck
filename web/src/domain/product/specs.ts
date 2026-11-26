/** 제품 상세 정보(항목·내용 줄). 서버 ProductSpecs와 같은 한도로 저장 전에 알려 준다. */
export type SpecLine = { label: string; value: string };

export const SPEC_LIMITS = { lines: 6, label: 20, value: 40 } as const;

/** 서버 응답(선택 필드)의 줄을 화면 값으로. 없으면 빈 목록. */
export function specLinesOf(lines?: { label?: string; value?: string }[]): SpecLine[] {
  return (lines ?? []).map(l => ({ label: l.label ?? "", value: l.value ?? "" }));
}

/** 판매 페이지 상세 후보. recommended는 미리 고르고, tooLong은 줄여야 저장할 수 있다. */
export type SpecCandidate = SpecLine & { recommended: boolean; tooLong: boolean };

export function specCandidatesOf(lines?: { label?: string; value?: string; recommended?: boolean; tooLong?: boolean }[]): SpecCandidate[] {
  return (lines ?? []).map(l => ({ label: l.label ?? "", value: l.value ?? "", recommended: !!l.recommended, tooLong: !!l.tooLong }));
}

/** 처음 고를 후보 번호: 추천 줄 */
export function recommendedIndexes(candidates: SpecCandidate[]): number[] {
  return candidates.flatMap((c, i) => (c.recommended ? [i] : []));
}

/** 고른 후보를 칸에 채울 수 없으면 이유 (카드 표는 최대 6줄) */
export function pickError(count: number): string | null {
  return count > SPEC_LIMITS.lines ? `카드에는 ${SPEC_LIMITS.lines}줄까지 들어가요. ${count - SPEC_LIMITS.lines}줄을 빼 주세요` : null;
}

/** 글자 수는 서버처럼 코드 포인트로 센다 (이모지 한 개 = 한 글자). */
function length(text: string) {
  return [...text].length;
}

/** 앞뒤 빈칸을 지우고, 항목·내용이 둘 다 빈 줄은 뺀다 (줄만 더하고 안 쓴 경우). */
export function cleanSpecs(lines: SpecLine[]): SpecLine[] {
  return lines.map(l => ({ label: l.label.trim(), value: l.value.trim() })).filter(l => l.label || l.value);
}

/** 저장할 수 없으면 이유, 괜찮으면 null. */
export function specsError(lines: SpecLine[]): string | null {
  const clean = cleanSpecs(lines);
  if (clean.length > SPEC_LIMITS.lines) return `상세 정보는 ${SPEC_LIMITS.lines}줄까지 적을 수 있어요`;
  for (const l of clean) {
    if (!l.label || !l.value) return "상세 정보의 항목과 내용을 모두 적어주세요";
    if (length(l.label) > SPEC_LIMITS.label) return `상세 정보 항목은 ${SPEC_LIMITS.label}자까지예요: ${l.label}`;
    if (length(l.value) > SPEC_LIMITS.value) return `상세 정보 내용은 ${SPEC_LIMITS.value}자까지예요: ${l.label}`;
  }
  return null;
}

/** 빈 줄 하나를 더한다. 한도에 닿으면 그대로. */
export function addSpecLine(lines: SpecLine[]): SpecLine[] {
  return lines.length >= SPEC_LIMITS.lines ? lines : [...lines, { label: "", value: "" }];
}

export function removeSpecLine(lines: SpecLine[], index: number): SpecLine[] {
  return lines.filter((_, i) => i !== index);
}

export function updateSpecLine(lines: SpecLine[], index: number, change: Partial<SpecLine>): SpecLine[] {
  return lines.map((l, i) => (i === index ? { ...l, ...change } : l));
}

/** 저장된 값과 화면 값이 같은지 (저장 버튼 표시용). */
export function sameSpecs(a: SpecLine[], b: SpecLine[]) {
  const x = cleanSpecs(a), y = cleanSpecs(b);
  return x.length === y.length && x.every((l, i) => l.label === y[i].label && l.value === y[i].value);
}
