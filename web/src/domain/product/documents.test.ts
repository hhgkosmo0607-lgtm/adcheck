import { expect, test } from "vitest";
import { anyDocWorking, brandDocDeleteMessage, brandDocDetail, DOC_MAX_BYTES, docDeleteMessage, docDetail, docStatus, documentProblem, newlyFinished, readDocuments } from "./documents";
import type { StoreDocument } from "./store-types";

const doc = (over: Partial<StoreDocument>): StoreDocument => ({ id: "d", name: "제안서.pdf", status: "DONE", ...over });

test("받는 형식과 30MB 한도를 올리기 전에 본다", () => {
  expect(documentProblem("제안서.PDF", 1000)).toBeNull();
  expect(documentProblem("메모.md", DOC_MAX_BYTES)).toBeNull();
  expect(documentProblem("라벨.PNG", 1000)).toBeNull();
  expect(documentProblem("음성.mp3", 1000)).toContain("올릴 수 없는 형식");
  expect(documentProblem("확장자없음", 1000)).toContain("올릴 수 없는 형식");
  expect(documentProblem("큰문서.pptx", DOC_MAX_BYTES + 1)).toContain("30MB");
  expect(documentProblem("빈.txt", 0)).toContain("빈 파일");
});

test("목록 읽기: id 없는 줄은 빼고 빈 칸은 null, 모르는 상태는 진행 중", () => {
  expect(readDocuments(null)).toEqual([]);
  const [a, b] = readDocuments([{ id: "a", name: "a.pdf", status: "DONE", factCount: 3, unreadPages: 0, error: null }, { id: "b", status: "새 상태" }, { name: "id 없음" }]);
  expect(a).toMatchObject({ id: "a", status: "DONE", factCount: 3, unreadPages: 0, error: null });
  expect(b).toMatchObject({ name: "이름 없는 문서", status: "RUNNING", factCount: null });
  expect(readDocuments([{ name: "id 없음" }])).toEqual([]);
});

test("읽는 중인 문서가 있으면 다시 읽고, 방금 끝난 문서를 알려 준다", () => {
  const before = [doc({ id: "a", status: "RUNNING" }), doc({ id: "b" })];
  expect(anyDocWorking(before)).toBe(true);
  expect(anyDocWorking([doc({}), doc({ status: "FAILED" })])).toBe(false);
  expect(anyDocWorking(null)).toBe(false);
  const after = [doc({ id: "a" }), doc({ id: "b" }), doc({ id: "c", status: "QUEUED" })];
  expect(newlyFinished(before, after).map(d => d.id)).toEqual(["a"]);
  expect(newlyFinished(null, after)).toEqual([]);
});

test("상태 라벨과 설명: 진행 단계, 뽑은 사실 수·못 읽은 쪽 수, 실패 이유", () => {
  expect(docStatus(doc({ status: "QUEUED" }))).toEqual({ label: "대기 중", tone: "accent" });
  expect(docStatus(doc({ status: "FAILED" })).tone).toBe("bad");
  expect(docDetail(doc({ status: "RUNNING", stage: "FACTS" }))).toBe("사실을 뽑고 있어요");
  expect(docDetail(doc({ status: "RUNNING", stage: "새 단계 글" }))).toBe("새 단계 글");
  expect(docDetail(doc({ status: "RUNNING" }))).toBe("문서를 읽고 있어요");
  expect(docDetail(doc({ factCount: 12, unreadPages: 2 }))).toBe("사실 12개를 뽑았어요 · 못 읽은 쪽 2쪽");
  expect(docDetail(doc({ factCount: 0 }))).toBe("뽑은 사실이 없어요");
  expect(docDetail(doc({ status: "FAILED", error: "암호가 걸린 문서예요" }))).toBe("암호가 걸린 문서예요");
  expect(docDetail(doc({ status: "FAILED" }))).toContain("읽지 못했어요");
});

test("문서를 지우면 그 문서의 사실도 지워진다고 알린다", () => {
  expect(docDeleteMessage(doc({ factCount: 4 }))).toContain("사실 4개");
  expect(docDeleteMessage(doc({ factCount: null }))).toContain("뽑은 사실을 함께");
});

test("브랜드에 한꺼번에 올린 문서는 몇 개 제품에 나눠 넣었는지 알린다", () => {
  expect(readDocuments([{ id: "a", status: "DONE", factCount: 5, productCount: 2 }])[0].productCount).toBe(2);
  expect(brandDocDetail(doc({ factCount: 5, productCount: 2 }))).toBe("제품 2개에 사실 5개를 나눠 넣었어요 (확정 대기)");
  expect(brandDocDetail(doc({ factCount: 3, productCount: 1, unreadPages: 4 }))).toContain("못 읽은 쪽 4쪽");
  expect(brandDocDetail(doc({ factCount: 0 }))).toBe("제품별로 나눌 사실을 찾지 못했어요");
  expect(brandDocDetail(doc({ status: "RUNNING", stage: "FACTS" }))).toBe("사실을 뽑고 있어요");
  expect(brandDocDeleteMessage(doc({ factCount: 5, productCount: 2 }))).toContain("새로 생긴 제품은 남아요");
  expect(brandDocDeleteMessage(doc({ factCount: 0 }))).toContain("뽑은 사실을 함께");
});
