"use client";

import { useRef, useState } from "react";
import { Button, ErrorText } from "@/ui/shared";
import { useConfirm } from "./confirm";

/** 확인한 뒤 삭제하고 성공했을 때만 목록 갱신·이동을 실행한다. */
export function DeleteButton({ label, message, onDelete, onDeleted, compact }: {
  label: string; message: string; onDelete: () => Promise<void>; onDeleted: () => void;
  /** 목록 칸 아래처럼 좁은 곳: 작은 글씨 버튼 */
  compact?: boolean;
}) {
  const confirm = useConfirm();
  const locked = useRef(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<unknown>(null);
  async function remove() {
    if (locked.current) return;
    locked.current = true;
    try {
      if (!await confirm({ title: `${label}할까요?`, message, danger: true, confirmLabel: "삭제" })) return;
      setBusy(true);
      setError(null);
      await onDelete();
      onDeleted();
    } catch (e) {
      setError(e);
    } finally {
      locked.current = false;
      setBusy(false);
    }
  }
  return <div>
    <Button variant={compact ? "ghost" : "danger"} busy={busy} onClick={remove}
      className={compact ? "px-1 py-0.5 text-[13px] font-normal" : undefined}>{label}</Button>
    {error != null && <ErrorText error={error} />}
  </div>;
}

export const adDeleteMessage = "이 광고의 요청·모든 결과물 버전·카드 그림·게시 기록을 지워요. 되돌릴 수 없어요. 인스타 게시물은 남아요. 만들거나 게시하는 중에는 지울 수 없어요.";
export const brandDeleteMessage = "브랜드와 제품(숨긴 것 포함)·사진·사실·문서·모든 광고와 버전·카드 그림·인스타 연결을 함께 지워요. 되돌릴 수 없어요. 인스타 게시물은 남아요. 만들거나 게시하는 중인 광고가 있으면 지울 수 없어요.";
