/**
 * 계속 늘어나는 목록(브랜드·제품)을 접어 보여 준다. 목록은 최근 쓴 순서로 와야 한다.
 * 접었을 때는 앞에서 limit개만 보이되, 고른 것은 뒤에 있어도 꼭 보인다. 숨긴 개수로 "펼치기 +N"을 그린다.
 */
export function collapse<T>(items: readonly T[], limit: number, expanded: boolean, isSelected: (item: T) => boolean): { shown: T[]; hidden: number } {
  if (expanded || items.length <= limit) return { shown: [...items], hidden: 0 };
  const head = items.slice(0, limit);
  const extra = items.slice(limit).filter(isSelected);
  const shown = [...head, ...extra];
  return { shown, hidden: items.length - shown.length };
}

/** 접은 목록 앞에 보일 개수: 브랜드 칩·제품 칩 */
export const COLLAPSED_BRANDS = 5;
export const COLLAPSED_PRODUCTS = 6;
