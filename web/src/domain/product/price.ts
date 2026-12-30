/** 원화 금액만 표시용으로 바꾼다. 범위나 조건을 적은 가격은 그대로 둔다. */
export function displayPrice(price: string): string {
  const match = /^(\d+|\d{1,3}(?:,\d{3})+)\s*원?$/.exec(price.trim());
  if (!match) return price;
  const digits = match[1].replaceAll(",", "").replace(/^0+(?=\d)/, "");
  return digits.replace(/\B(?=(\d{3})+$)/g, ",") + "원";
}
