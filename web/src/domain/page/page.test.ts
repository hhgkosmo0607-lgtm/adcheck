import { describe, expect, it } from "vitest";
import { canCreatePage, createBody, createLabel, formatWhen, isDone, isFailed, isWorking, kindHint, kindLabel, NEEDS_FACTS, showsImages, stageText, statusLabel, statusTone, summaryCheck } from "./page";
import { blockKey, canChangePhotos, canRemoveSection, categoryLabel, evidenceLabel, factOf, hasNotice, movedOrder, sectionLabel, specRow, stockFor } from "./sections";
import { applySuggestion, blockFindings, blockSeverity, canExport, editPatch, findingTarget, firstFixTarget, fixLabel, reportCounts, reportSummary, roParticle, ruleLabel, severityLabel, suggestionPatch } from "./review";
import { EXPORT_BLOCKED, exportChoices, fileBase, imageFileName, plainText } from "./export";
import type { PageFinding, PageView } from "./types";

const page: PageView = {
  id: "p1", productId: "prod", kind: "BLOG", status: "DONE", title: "가벼운 텀블러 이야기",
  sections: [
    { kind: "INTRO", heading: null, blocks: [{ type: "TEXT", text: "350ml 용량이라 가방에 쏙 들어가요.", factIds: ["F1"] }] },
    { kind: "BODY", heading: "이런 점이 좋아요", blocks: [
      { type: "BULLET", text: "무게 200g", factIds: ["F2"] },
      { type: "BULLET", text: "6시간 보냉", factIds: [] },
      { type: "TEXT", text: "매일 들고 다니기 좋아요." },
      { type: "SPEC_ROW", text: "소재|스테인리스 | 304" },
      { type: "NOTICE", text: "식기세척기는 쓰지 마세요." },
    ] },
  ],
  report: { passed: false, findings: [
    { rule: "NUMBER", severity: "FAIL", sectionIndex: 0, blockIndex: 0, found: "350ml", suggest: "500ml", message: "자료에는 500ml예요" },
    { rule: "MEANING", severity: "CHECK", sectionIndex: 1, blockIndex: 2, found: "매일 들고 다니기 좋아요.", suggest: null, message: "근거를 확인해 주세요" },
  ] },
  dropped: [], facts: [{ code: "F1", content: "용량 500ml", evidence: "상세 정보" }], images: [], error: null,
};
const finding = (over: Partial<PageFinding>): PageFinding => ({ rule: "NUMBER", severity: "FAIL", sectionIndex: 0, blockIndex: 0, ...over });

describe("종류·상태", () => {
  it("종류별 라벨과 화면 모양을 한 곳에서 고른다", () => {
    expect([kindLabel("BLOG"), kindLabel("DETAIL"), kindLabel("NEW")]).toEqual(["블로그 글", "상세페이지", "NEW"]);
    expect([createLabel("BLOG"), createLabel("DETAIL")]).toEqual(["블로그 글 만들기", "상세페이지 만들기"]);
    expect([showsImages("BLOG"), showsImages("DETAIL")]).toEqual([false, true]);
  });
  it("대기·제작 중만 진행 중으로 본다", () => {
    expect(["QUEUED", "RUNNING", "DONE", "FAILED", undefined, null].map(isWorking)).toEqual([true, true, false, false, false, false]);
    expect([isDone("DONE"), isDone("RUNNING"), isFailed("FAILED"), isFailed("DONE")]).toEqual([true, false, true, false]);
    expect(["QUEUED", "RUNNING", "DONE", "FAILED"].map(statusLabel)).toEqual(["제작 대기", "제작 중", "완료", "실패"]);
    expect(["RUNNING", "DONE", "FAILED"].map(statusTone)).toEqual(["accent", "ok", "bad"]);
  });
  it("진행 단계 글: 대기, 아는 단계, 서버가 준 글, 없을 때", () => {
    expect(stageText({ status: "QUEUED", stage: "COPY", kind: "BLOG" })).toBe("곧 시작해요");
    expect(stageText({ status: "RUNNING", stage: "COPY", kind: "BLOG" })).toBe("글을 쓰고 있어요");
    expect(stageText({ status: "RUNNING", stage: "REVIEW", kind: "DETAIL" })).toBe("사실과 맞는지 검수하고 있어요");
    expect(stageText({ status: "RUNNING", stage: "이미지를 자르는 중", kind: "DETAIL" })).toBe("이미지를 자르는 중");
    expect(stageText({ status: "RUNNING", stage: null, kind: "DETAIL" })).toBe("상세페이지를 만들고 있어요");
  });
  it("목록의 검수 칸은 완료된 것만 보인다", () => {
    expect(summaryCheck({ status: "RUNNING", passed: false })).toBeNull();
    expect(summaryCheck({ status: "DONE", passed: true })).toEqual({ label: "검수 통과", tone: "ok" });
    expect(summaryCheck({ status: "DONE", passed: false })).toEqual({ label: "고칠 곳 있음", tone: "bad" });
  });
  it("만들기 요청은 빈 선택 칸을 보내지 않는다", () => {
    expect(createBody("BLOG", { includePrice: true, mustInclude: "  ", tone: "" })).toEqual({ kind: "BLOG", includePrice: true });
    expect(createBody("DETAIL", { includePrice: false, mustInclude: " 무료 배송 ", tone: " 편하게 " }))
      .toEqual({ kind: "DETAIL", includePrice: false, mustInclude: "무료 배송", tone: "편하게" });
  });
});

describe("구역·블록", () => {
  it("구역 이름과 표 줄 나누기", () => {
    // 이름은 서버가 구역마다 보낸다. 없으면(예전 응답) 종류 이름 그대로
    expect(sectionLabel({ kind: "HERO", label: "첫 화면" })).toBe("첫 화면");
    expect(sectionLabel({ kind: "PURCHASE", label: null })).toBe("PURCHASE");
    expect(sectionLabel({ kind: "FEATURE", label: "  " })).toBe("FEATURE");
    expect(specRow("소재|스테인리스 | 304")).toEqual({ name: "소재", value: "스테인리스 | 304" });
    expect(specRow("값만")).toEqual({ name: "", value: "값만" });
  });
  it("근거 번호로 사실을 찾고 없는 번호는 null", () => {
    expect(factOf(page.facts, "F1")?.content).toBe("용량 500ml");
    expect(factOf(page.facts, "F9")).toBeNull();
    expect(factOf(null, "F1")).toBeNull();
  });
});

describe("검수", () => {
  it("규칙 이름을 쉬운 말로 바꾼다", () => {
    expect(ruleLabel("NUMBER")).toBe("자료와 다른 숫자");
    expect(["UNKNOWN_FACT", "LEFTOVER", "SUPERLATIVE", "MEDICAL", "FORBIDDEN", "EMPTY"].map(ruleLabel).every(l => !/[A-Z]/.test(l))).toBe(true);
    expect(ruleLabel("SOMETHING_NEW")).toBe("확인이 필요한 곳");
  });
  it("FAIL은 고쳐야 함, CHECK는 확인 권장", () => {
    expect(severityLabel({ severity: "FAIL" })).toEqual({ label: "고쳐야 함", tone: "bad" });
    expect(severityLabel({ severity: "CHECK" })).toEqual({ label: "확인 권장", tone: "warn" });
  });
  it("요약은 통과 여부와 개수를 알린다", () => {
    expect(reportSummary(page)).toEqual({ passed: false, title: "검수에서 실패한 항목이 있어요", detail: "고쳐야 할 곳 1개 · 확인하면 좋은 곳 1개" });
    expect(reportSummary({ report: { passed: true, findings: [] } })).toEqual({ passed: true, title: "검수를 통과했어요", detail: "걸린 곳이 없어요" });
    expect(reportSummary({ report: null }).passed).toBe(false);
  });
  it("블록에 걸린 지적 중 무거운 쪽으로 표시한다", () => {
    expect(blockSeverity(page, 0, 0)).toBe("bad");
    expect(blockSeverity(page, 1, 2)).toBe("warn");
    expect(blockSeverity(page, 1, 0)).toBeNull();
  });
  it("본문에서 보기는 실제로 있는 블록·구역만 가리킨다", () => {
    expect(findingTarget(page, finding({}))).toBe(blockKey(0, 0));
    expect(findingTarget(page, finding({ sectionIndex: 1, blockIndex: null }))).toBe("page-section-1");
    expect(findingTarget(page, finding({ sectionIndex: 0, blockIndex: 7 }))).toBeNull();
    expect(findingTarget(page, finding({ sectionIndex: null, blockIndex: null }))).toBeNull();
  });
  it("받침에 맞춰 (으)로를 고른다", () => {
    expect([roParticle("29,000원"), roParticle("스테인리스"), roParticle("물"), roParticle("30"), roParticle("12"), roParticle("500ml"), roParticle("30%")])
      .toEqual(["으로", "로", "로", "으로", "로", "(으)로", "(으)로"]);
    expect(fixLabel("500ml")).toBe("‘500ml’(으)로 고치기");
    expect(fixLabel("29,000원")).toBe("‘29,000원’으로 고치기");
  });
  it("틀린 낱말을 처음 한 곳만 바꾼다", () => {
    expect(applySuggestion("350ml 용량, 350ml 병", "350ml", "500ml")).toBe("500ml 용량, 350ml 병");
    expect(applySuggestion("값 $1", "$1", "$&")).toBe("값 $&");
    expect(applySuggestion("없는 글", "350ml", "500ml")).toBeNull();
    expect(applySuggestion("350ml", "350ml", null)).toBeNull();
    expect(applySuggestion("350ml", "", "500ml")).toBeNull();
  });
  it("고치기 PATCH 본문을 만들고, 고칠 수 없으면 null", () => {
    expect(suggestionPatch(page, page.report!.findings![0])).toEqual({ sectionIndex: 0, blockIndex: 0, text: "500ml 용량이라 가방에 쏙 들어가요." });
    expect(suggestionPatch(page, page.report!.findings![1])).toBeNull();
    expect(suggestionPatch(page, finding({ found: "없는 말", suggest: "500ml" }))).toBeNull();
    expect(suggestionPatch(page, finding({ blockIndex: null, found: "350ml", suggest: "500ml" }))).toBeNull();
    expect(suggestionPatch(page, finding({ found: "350ml", suggest: "350ml" }))).toBeNull();
  });
  it("직접 고친 글은 바뀌었을 때만 보낸다", () => {
    expect(editPatch(page, 1, 0, " 무게 180g ")).toEqual({ sectionIndex: 1, blockIndex: 0, text: "무게 180g" });
    expect(editPatch(page, 1, 0, "무게 200g")).toBeNull();
    expect(editPatch(page, 1, 0, "  ")).toBeNull();
    expect(editPatch(page, 5, 0, "글")).toBeNull();
  });
});

describe("내보내기", () => {
  it("검수를 통과해야 내보낼 수 있다", () => {
    expect(canExport(page)).toBe(false);
    expect(canExport({ report: { passed: true } })).toBe(true);
    expect(canExport({ report: null })).toBe(false);
    expect(EXPORT_BLOCKED).toBe("검수에서 실패한 항목을 고치면 내보낼 수 있어요");
  });
  it("종류별 선택지: 블로그는 글·서식·md, 상세페이지는 이미지·HTML", () => {
    expect(exportChoices("BLOG").map(c => [c.label, c.format])).toEqual([["글 복사", undefined], ["서식 포함 복사", "html"], [".md 내려받기", "md"]]);
    expect(exportChoices("DETAIL").map(c => [c.label, c.format])).toEqual([["이미지 내려받기", undefined], ["HTML 복사", "html"]]);
    expect(exportChoices("NEW")).toEqual([]);
  });
  it("글 복사는 제목·구역 제목·문단을 띄우고 목록은 붙여 쓴다", () => {
    expect(plainText(page)).toBe([
      "가벼운 텀블러 이야기", "", "350ml 용량이라 가방에 쏙 들어가요.", "", "이런 점이 좋아요", "",
      "- 무게 200g", "- 6시간 보냉", "", "매일 들고 다니기 좋아요.", "", "소재: 스테인리스 | 304", "", "식기세척기는 쓰지 마세요.",
    ].join("\n"));
    expect(plainText({ title: null, sections: null })).toBe("");
  });
  it("파일 이름에서 쓸 수 없는 글자를 빼고 이미지는 번호를 붙인다", () => {
    expect(fileBase({ title: ' 여름/특가: "텀블러"? ', kind: "BLOG" })).toBe("여름 특가 텀블러");
    expect(fileBase({ title: "", kind: "DETAIL" })).toBe("상세페이지");
    expect(imageFileName({ title: "텀블러", kind: "DETAIL" }, "https://example.invalid/a/1.JPG?sig=x", 0)).toBe("텀블러-01.jpg");
    expect(imageFileName({ title: "텀블러", kind: "DETAIL" }, "https://example.invalid/a/img", 11)).toBe("텀블러-12.png");
  });
  it("만든 때는 한국 시간으로 짧게, 읽을 수 없으면 빈 글", () => {
    expect(formatWhen("2026-11-26T03:05:00Z")).toMatch(/26\. 11\. 26\..*12:05/);
    expect([formatWhen(null), formatWhen("엉뚱한 값")]).toEqual(["", ""]);
  });
});

describe("근거 이름·검수 상태·만들기 전 확인", () => {
  it("내부 번호를 '근거 N'으로 보인다. 숫자가 없으면 목록 순서, 그것도 없으면 '근거'", () => {
    expect(evidenceLabel("fact_01")).toBe("근거 1");
    expect(evidenceLabel("fact_12")).toBe("근거 12");
    expect(evidenceLabel("F2")).toBe("근거 2");
    expect(evidenceLabel("fact_03_b")).toBe("근거 3");
    const facts = [{ code: "alpha", content: "가" }, { code: "beta", content: "나" }];
    expect(evidenceLabel("beta", facts)).toBe("근거 2");
    expect(evidenceLabel("gamma", facts)).toBe("근거");
    expect(evidenceLabel("gamma")).toBe("근거");
  });
  it("검수 상태는 고쳐야 할 곳과 확인 권장을 따로 센다", () => {
    expect(reportCounts(page)).toEqual({ passed: false, fails: 1, checks: 1 });
    expect(reportCounts({ report: { passed: true, findings: [] } })).toEqual({ passed: true, fails: 0, checks: 0 });
    expect(reportCounts({ report: null })).toEqual({ passed: false, fails: 0, checks: 0 });
  });
  it("블록의 지적은 고쳐야 할 것이 앞에 오고, 다른 블록 것은 섞이지 않는다", () => {
    const extra: PageFinding = { rule: "SUPERLATIVE", severity: "FAIL", sectionIndex: 1, blockIndex: 2, found: "좋아요" };
    const withExtra = { report: { passed: false, findings: [...page.report!.findings!, extra] } };
    expect(blockFindings(withExtra, 1, 2).map(f => f.rule)).toEqual(["SUPERLATIVE", "MEANING"]);
    expect(blockFindings(withExtra, 0, 0).map(f => f.rule)).toEqual(["NUMBER"]);
    expect(blockFindings(withExtra, 1, 0)).toEqual([]);
  });
  it("고칠 곳 보기는 고쳐야 할 첫 지적의 본문 자리로 간다. 확인 권장뿐이거나 본문에 없으면 null", () => {
    expect(firstFixTarget(page)).toBe("page-block-0-0");
    const onlyChecks = { ...page, report: { passed: true, findings: [page.report!.findings![1]] } };
    expect(firstFixTarget(onlyChecks)).toBeNull();
    const missing = { ...page, report: { passed: false, findings: [{ rule: "EMPTY", severity: "FAIL" as const, sectionIndex: -1, blockIndex: -1 }, page.report!.findings![0]] } };
    expect(firstFixTarget(missing)).toBe("page-block-0-0");
    expect(firstFixTarget({ ...page, report: { passed: false, findings: [{ rule: "EMPTY", severity: "FAIL", sectionIndex: 9, blockIndex: 0 }] } })).toBeNull();
  });
  it("확정된 사실이 없으면 블로그 글·상세페이지를 만들 수 없다고 미리 알린다", () => {
    expect([canCreatePage(0), canCreatePage(null), canCreatePage(undefined), canCreatePage(1)]).toEqual([false, false, false, true]);
    expect(NEEDS_FACTS).toContain("사실");
    expect([kindHint("BLOG"), kindHint("DETAIL")].every(h => h.length > 0)).toBe(true);
  });
});

describe("구역 편집", () => {
  const page: PageView = {
    id: "p", productId: "prod", kind: "DETAIL", status: "DONE",
    sections: [
      { kind: "HERO", blocks: [{ type: "TEXT", text: "대표" }] },
      { kind: "FEATURE", blocks: [{ type: "TEXT", text: "특징" }] },
      { kind: "PURCHASE", blocks: [{ type: "NOTICE", text: "필수 고지" }, { type: "SPEC_ROW", text: "제품|가방" }] },
    ],
    photos: [{ id: "ph1", url: "https://x/1.jpg" }],
  };

  it("한 칸 옮긴 순서를 만들고, 끝에서 더 갈 수 없으면 null", () => {
    expect(movedOrder(3, 1, -1)).toEqual([1, 0, 2]);
    expect(movedOrder(3, 1, 1)).toEqual([0, 2, 1]);
    expect(movedOrder(3, 0, -1)).toBeNull();
    expect(movedOrder(3, 2, 1)).toBeNull();
    expect(movedOrder(3, 5, 1)).toBeNull();
  });

  it("필수 고지가 든 구역과 하나뿐인 구역은 지울 수 없다", () => {
    expect(hasNotice(page.sections![2])).toBe(true);
    expect(canRemoveSection(page, 1)).toBe(true);
    expect(canRemoveSection(page, 2)).toBe(false);
    expect(canRemoveSection(page, 9)).toBe(false);
    expect(canRemoveSection({ sections: [page.sections![0]] }, 0)).toBe(false);
  });

  it("첫 구역·도입·상세 구역·제품 사진에는 참고 이미지를 보이지 않는다", () => {
    const stock = { provider: "Pexels", providerPhotoId: "7", photographer: "이름", photographerUrl: "/author", photoPageUrl: "/photo", imageUrl: "/sky.jpg", stock: true };
    const body = { kind: "BODY" as const, stockPhoto: stock };
    expect(stockFor(body, 1)).toEqual(stock);
    expect(stockFor(body, 0)).toBeNull();
    expect(stockFor({ ...body, kind: "INTRO" }, 1)).toBeNull();
    expect(stockFor({ ...body, kind: "HERO" }, 1)).toBeNull();
    expect(stockFor({ ...body, photoId: "product" }, 1)).toBeNull();
    expect(stockFor({ ...body, photoUrl: "/product" }, 1)).toBeNull();
  });

  it("제품 사진이 있으면 블로그와 상세페이지에서 바꿀 수 있다", () => {
    expect(canChangePhotos(page)).toBe(true);
    expect(canChangePhotos({ ...page, photos: [] })).toBe(false);
    expect(canChangePhotos({ ...page, kind: "BLOG" })).toBe(true);
  });
});

describe("업종별 구성", () => {
  it("구성 이름은 서버가 보낸 이름으로", () => {
    expect(categoryLabel({ category: "CLOTHING", categoryLabel: "의류" })).toBe("의류 구성");
    expect(categoryLabel({ category: "COSMETICS", categoryLabel: "화장품" })).toBe("화장품 구성");
    expect(categoryLabel({ category: "FOOD", categoryLabel: "식품" })).toBe("식품 구성");
    expect(sectionLabel({ kind: "RAW_MATERIALS", label: "원재료" })).toBe("원재료");
    expect(sectionLabel({ kind: "NUTRITION", label: "영양정보" })).toBe("영양정보");
    expect(sectionLabel({ kind: "HOWTO", label: "먹는 법·보관" })).toBe("먹는 법·보관");
    // 서버가 이름을 보내지 않은 예전 응답은 종류 이름으로
    expect(categoryLabel({ category: "GENERAL" })).toBe("GENERAL 구성");
    expect(categoryLabel({ category: null, categoryLabel: null })).toBeNull();
  });
});
