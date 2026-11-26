import { readdirSync, readFileSync, statSync } from "node:fs";
import { ESLint } from "eslint";
import { describe, expect, it } from "vitest";

const eslint = new ESLint();
async function violations(source: string) {
  const [result] = await eslint.lintText(source, { filePath: "src/ui/ad-create/composition-picker.tsx" });
  return result.messages.filter(m => m.ruleId === "no-restricted-syntax");
}

describe("제작 화면의 정책 경계", () => {
  it("직접·반대쪽 비교와 계산 속성 저장 우회를 막는다", async () => {
    expect(await violations('if (genre === "APP") {} if ("MIXED" !== template) {} window["localStorage"];')).toHaveLength(3);
  });
  it("도메인 위임과 표시용 라벨 비교는 허용한다", async () => {
    expect(await violations('separateScreens(genre); isMixed(template); if (template === "PRODUCT_INTRO") showLabel();')).toHaveLength(0);
  });
});

// 서버 규격의 업무 종류 값(장르·구성·상태 등)을 domain 밖에서 직접 비교하는 곳이 늘지 않게 한다.
// 기준 목록(kind-spread-baseline.txt)과 다르면 실패: 새 비교는 domain 정책 함수로 모으거나, 그 자리가 맞으면 목록에 더한다.
const KIND_COMPARE = /(?:[!=]==?\s*["']([A-Z][A-Z0-9_]+)["']|["']([A-Z][A-Z0-9_]+)["']\s*[!=]==?|case\s+["']([A-Z][A-Z0-9_]+)["']\s*:)/g;

function kindValues(): Set<string> {
  const out = new Set<string>();
  const walk = (o: unknown): void => {
    if (Array.isArray(o)) { o.forEach(walk); return; }
    if (o && typeof o === "object") {
      const e = (o as { enum?: unknown }).enum;
      if (Array.isArray(e)) e.forEach(v => { if (typeof v === "string" && /^[A-Z][A-Z0-9_]+$/.test(v)) out.add(v); });
      Object.values(o).forEach(walk);
    }
  };
  walk(JSON.parse(readFileSync("src/api/openapi.json", "utf8")));
  return out;
}

export function kindComparisons(files: Map<string, string>, kinds: Set<string>): Set<string> {
  const out = new Set<string>();
  for (const [file, source] of files) {
    for (const m of source.matchAll(KIND_COMPARE)) {
      const value = m[1] ?? m[2] ?? m[3];
      if (kinds.has(value)) out.add(`${file}: ${value}`);
    }
  }
  return out;
}

function sourceFiles(): Map<string, string> {
  const files = new Map<string, string>();
  const visit = (dir: string) => {
    for (const name of readdirSync(dir)) {
      const path = `${dir}/${name}`;
      if (statSync(path).isDirectory()) { if (!["api", "domain"].includes(name)) visit(path); continue; }
      if (/\.tsx?$/.test(name) && !/\.test\.tsx?$/.test(name)) files.set(path, readFileSync(path, "utf8"));
    }
  };
  visit("src");
  return files;
}

describe("업무 종류 값 비교의 퍼짐", () => {
  it("domain 밖의 종류 값 비교가 기준 목록과 같다", () => {
    const baseline = new Set(readFileSync("kind-spread-baseline.txt", "utf8").split("\n").map(l => l.split("#")[0].trim()).filter(Boolean));
    const actual = kindComparisons(sourceFiles(), kindValues());
    expect([...actual].filter(l => !baseline.has(l)), "새 비교: domain 정책 함수로 모으거나 kind-spread-baseline.txt에 더하기").toEqual([]);
    expect([...baseline].filter(l => !actual.has(l)), "더는 없는 줄: kind-spread-baseline.txt에서 지우기").toEqual([]);
  });
  it("양쪽 비교·case를 잡고 종류가 아닌 글자는 넘긴다", () => {
    const found = kindComparisons(new Map([["a.ts", 'x === "MIXED"; "APP" !== y; switch (k) { case "DONE": } z === "hello"; w === "OTHER";']]), new Set(["MIXED", "APP", "DONE"]));
    expect([...found]).toEqual(["a.ts: MIXED", "a.ts: APP", "a.ts: DONE"]);
  });
});
