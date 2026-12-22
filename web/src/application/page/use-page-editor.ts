"use client";

import { useState } from "react";
import { blockKey, movedOrder, ORDER_KEY } from "@/domain/page/sections";
import { editPatch, suggestionPatch } from "@/domain/page/review";
import type { BlockPatch, PageFinding, PageView } from "@/domain/page/types";
import { useRepositories } from "../repositories";

const RECHECK_KEY = "recheck";

/** 블록 글 고치기·지우기·검수 제안 적용, 구역 순서·지우기·사진 바꾸기. 서버가 다시 검수한 결과로 화면을 바꾼다. */
export function usePageEditor(page: PageView, onChanged: (page: PageView) => void) {
  const repositories = useRepositories();
  /** 처리 중인 블록·구역의 이름표 */
  const [busy, setBusy] = useState<string | null>(null);
  const [error, setError] = useState<unknown>(null);

  /** 한 번에 하나만 보낸다. 실패하면 화면을 그대로 두고 오류를 알린다 */
  async function run(key: string, call: () => Promise<PageView>): Promise<boolean> {
    if (busy) return false;
    setBusy(key);
    setError(null);
    try {
      onChanged(await call());
      return true;
    } catch (e) {
      setError(e);
      return false;
    } finally {
      setBusy(null);
    }
  }

  function patch(body: BlockPatch): Promise<boolean> {
    return run(blockKey(body.sectionIndex, body.blockIndex), () => repositories.page.patchBlock({ id: page.id }, body));
  }

  return {
    busy,
    error,
    /** 바뀐 게 없으면 서버에 보내지 않고 성공으로 본다 */
    async edit(sectionIndex: number, blockIndex: number, draft: string) {
      const body = editPatch(page, sectionIndex, blockIndex, draft);
      return body ? patch(body) : true;
    },
    remove(sectionIndex: number, blockIndex: number) {
      return patch({ sectionIndex, blockIndex, remove: true });
    },
    /** 구역을 한 칸 위(-1)·아래(1)로. 더 갈 곳이 없으면 보내지 않는다 */
    async moveSection(sectionIndex: number, step: -1 | 1) {
      const order = movedOrder(page.sections?.length ?? 0, sectionIndex, step);
      return order ? run(ORDER_KEY, () => repositories.page.reorderSections({ id: page.id }, order)) : false;
    },
    removeSection(sectionIndex: number) {
      return run(blockKey(sectionIndex, null), () => repositories.page.removeSection({ id: page.id, index: sectionIndex }));
    },
    /** photoId가 null이면 사진을 뺀다. 지금 사진과 같으면 보내지 않는다 */
    async changePhoto(sectionIndex: number, photoId: string | null) {
      const section = page.sections?.[sectionIndex];
      if (!section?.stockPhoto && (section?.photoId ?? null) === photoId) return true;
      return run(blockKey(sectionIndex, null), () => repositories.page.changeSectionPhoto({ id: page.id, index: sectionIndex }, photoId));
    },
    anotherStockPhoto(index: number) {
      return run(blockKey(index, null), () => repositories.page.anotherStockPhoto({ id: page.id, index }));
    },
    /** 글은 그대로 두고 지금 사실·금지 표현으로 다시 검수한다 (원본을 바로잡은 뒤 막힌 글을 풀 때) */
    recheck() {
      return run(RECHECK_KEY, () => repositories.page.recheck({ id: page.id }));
    },
    /** 서버에 저장된 글과 검수 결과를 다시 읽는다 (내보내기가 다시 검수해 막았을 때) */
    async refresh() {
      try {
        onChanged(await repositories.page.get({ id: page.id }));
      } catch (e) {
        setError(e);
      }
    },
    /** 틀린 낱말(found)을 바꿀 값(suggest)으로 바꿔 저장한다 */
    async applyFix(finding: PageFinding) {
      const body = suggestionPatch(page, finding);
      return body ? patch(body) : false;
    },
  };
}
