import { expect, test } from "vitest";
import { ACCOUNT_NAV, activeNav, NAV } from "./navigation";

test("메뉴는 홈·만들기·내 저장소·받은 글 검수, 아래에 브랜드 설정·AI 연결", () => {
  expect(NAV.map(item => [item.label, item.href])).toEqual([["홈", "/home"], ["만들기", "/make"], ["내 저장소", "/store"], ["받은 글 검수", "/check"]]);
  expect(ACCOUNT_NAV.map(item => item.href)).toEqual(["/shop", "/account/ai"]);
});

test("하위 화면과 예전 주소에서도 속한 메뉴가 켜진다", () => {
  expect(activeNav("/home")).toBe("/home");
  expect(activeNav("/requests/abc")).toBe("/home");
  expect(activeNav("/make/result?ids=a,b")).toBe("/make");
  expect(activeNav("/new?product=p1")).toBe("/make");
  expect(activeNav("/pages/p1")).toBe("/make");
  expect(activeNav("/store")).toBe("/store");
  expect(activeNav("/products/p1")).toBe("/store");
  expect(activeNav("/check")).toBe("/check");
  expect(activeNav("/brands/b1")).toBe("/shop");
  expect(activeNav("/instagram/connected")).toBe("/shop");
  expect(activeNav("/account/ai")).toBe("/account/ai");
});

test("앞부분만 같은 다른 주소와 메뉴 밖 화면은 켜지 않는다", () => {
  expect(activeNav("/newsletter")).toBeNull();
  expect(activeNav("/homepage")).toBeNull();
  expect(activeNav("/makeup")).toBeNull();
  expect(activeNav("/account")).toBeNull();
  expect(activeNav("/")).toBeNull();
});

test("메뉴마다 자기 주소를 갖고, 한 주소는 한 메뉴에만 속한다", () => {
  const all = [...NAV, ...ACCOUNT_NAV];
  const owned = all.flatMap(item => item.owns);
  expect(new Set(owned).size).toBe(owned.length);
  for (const item of all) expect(activeNav(item.href)).toBe(item.href);
});
