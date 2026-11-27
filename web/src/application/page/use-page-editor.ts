"use client";

import { useState } from "react";
import { blockKey, editPatch, suggestionPatch } from "@/domain/page/page";
import type { BlockPatch, PageFinding, PageView } from "@/domain/page/types";
import { useRepositories } from "../repositories";

/** 블록 글 고치기·지우기·검수 제안 적용. 서버가 다시 검수한 결과로 화면을 바꾼다. */
export function usePageEditor(page: PageView, onChanged: (page: PageView) => void) {
  const repositories = useRepositories();
  /** 처리 중인 블록의 이름표 */
  const [busy, setBusy] = useState<string | null>(null);
  const [error, setError] = useState<unknown>(null);

  async function patch(body: BlockPatch): Promise<boolean> {
    if (busy) return false;
    setBusy(blockKey(body.sectionIndex, body.blockIndex));
    setError(null);
    try {
      onChanged(await repositories.page.patchBlock({ id: page.id }, body));
      return true;
    } catch (e) {
      setError(e);
      return false;
    } finally {
      setBusy(null);
    }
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
