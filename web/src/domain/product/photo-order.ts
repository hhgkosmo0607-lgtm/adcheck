/** 제품 사진 순서. 맨 앞 사진이 대표(광고 표지)다. 서버 ProductPhotos와 같은 뜻. */

/** from 자리의 사진을 to 자리로 옮긴 새 목록. 자리를 벗어나면 그대로 돌려준다 */
export function movePhoto<T>(photos: readonly T[], from: number, to: number): T[] {
  const list = [...photos];
  if (from === to || from < 0 || to < 0 || from >= list.length || to >= list.length) return list;
  const [moved] = list.splice(from, 1);
  list.splice(to, 0, moved);
  return list;
}

/** 대표 사진인지 (순서상 맨 앞) */
export function isCover(index: number): boolean {
  return index === 0;
}

/** 순서가 실제로 바뀌었는지 (같으면 저장하지 않는다) */
export function sameOrder(a: readonly string[], b: readonly string[]): boolean {
  return a.length === b.length && a.every((id, i) => id === b[i]);
}
