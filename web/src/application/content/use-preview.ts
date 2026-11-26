"use client";

import { useEffect, useState } from "react";
import { useRepositories } from "../repositories";
import { useLoad } from "../shared/use-load";
import type { RequestView } from "../shared/types";

export function usePreview(request: RequestView, onChanged: () => void) {
  const repositories = useRepositories();
  const content = request.content!;
  const account = useLoad(() => repositories.brand.instagram(request.brandId!), [request.brandId]);
  const [busy, setBusy] = useState<string | null>(null);
  const [error, setError] = useState<unknown>(null);
  // 고치는 중: 문장 고치기 또는 카드 사진 바꾸기 (null이면 할 일 목록)
  const [editing, setEditing] = useState<"copy" | "photo" | null>(null);
  // 사진 바꾸기에서 고른 카드. 왼쪽 미리보기도 그 카드로 넘긴다
  const [photoCard, setPhotoCard] = useState<number | null>(null);
  // undo: 방금 저장하기 전 버전. 알림의 "되돌리기"나 ⌘Z로 그 버전을 되살린다
  const [notice, setNotice] = useState<{ text: string; undo?: string } | null>(null);
  // 이전 버전 보기 (null이면 최신)
  const [viewing, setViewing] = useState<number | null>(null);
  const old = useLoad(
    () =>
      viewing == null
        ? Promise.resolve(null)
        : repositories.request.version({ id: request.id!, version: viewing }),
    [request.id, viewing],
  );
  const shown = viewing != null && old.data?.version === viewing ? old.data : content;
  const needsConfirm = (content.generalKnowledge?.length ?? 0) > 0 && !content.knowledgeConfirmed;

  async function act(name: string, fn: () => Promise<unknown>) {
    setBusy(name);
    setError(null);
    try {
      await fn();
      onChanged();
    } catch (err) {
      setError(err);
    } finally {
      setBusy(null);
    }
  }

  async function restore(contentId: string, label: string) {
    await act("restore", async () => {
      const r = await repositories.content.restore({ id: contentId });
      setViewing(null);
      setEditing(null);
      setNotice({ text: `${label} (새 버전 v${r.version})` });
    });
  }

  // ⌘Z / Ctrl+Z: 글자 칸 밖에서 누르면 방금 저장한 것을 되돌린다 (글자 칸 안에서는 브라우저의 입력 되돌리기)
  const undo = notice?.undo;
  useEffect(() => {
    if (!undo) return;
    function onKey(e: KeyboardEvent) {
      if (!(e.metaKey || e.ctrlKey) || e.shiftKey || e.key.toLowerCase() !== "z") return;
      const t = e.target as HTMLElement | null;
      if (t && (t.closest("input, textarea, [contenteditable=true]") != null)) return;
      e.preventDefault();
      void restore(undo!, "방금 고친 것을 되돌렸어요");
    }
    return repositories.browser.onKeyDown(onKey);
    // restore는 매번 새로 만들어지지만 undo 대상만 바뀌면 된다
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [undo, repositories.browser]);

  return { repositories, content, account, busy, error, editing, setEditing, photoCard, setPhotoCard, notice, setNotice, viewing, setViewing, old, shown, needsConfirm, act, restore };
}
