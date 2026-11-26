"use client";

import { useRepositories } from "@/application/repositories";
import { useState } from "react";
import { useRouter } from "next/navigation";
import { useAuth } from "@/application/auth/auth-provider";
import { Button, ErrorText } from "@/ui/shared";
import { useConfirm } from "@/ui/shared/confirm";

/** 삭제 성공 뒤에는 같은 토큰으로 API를 다시 부르지 않고 로그아웃한다. */
export function DeleteAccount() {
  const repositories = useRepositories();
  const ask = useConfirm();
  const { signOut } = useAuth();
  const router = useRouter();
  const [busy, setBusy] = useState(false);
  const [deleted, setDeleted] = useState(false);
  const [error, setError] = useState<unknown>(null);
  async function remove() {
    if (!deleted && !await ask({
      title: "계정을 지울까요?",
      message: "사진·카드 이미지·브랜드·제품·광고·게시 기록·인스타 연결·로그인 계정이 모두 지워지고 되돌릴 수 없어요.\n\n인스타그램에 이미 올린 게시물은 인스타 앱에서 직접 지워 주세요.",
      acknowledgement: "모두 지워지는 것을 이해했어요",
      confirmLabel: "계정 삭제", danger: true,
    })) return;
    setBusy(true); setError(null);
    try {
      if (!deleted) {
        await repositories.account.deleteAccount({ confirm: true });
        setDeleted(true);
      }
      await signOut();
      router.replace("/login");
    } catch (e) { setError(e); } finally { setBusy(false); }
  }
  return <div>
    <Button variant="ghost" size="sm" className="min-h-10 w-full justify-start font-medium text-bad hover:bg-bad/5 hover:text-bad" busy={busy} onClick={remove}>{deleted ? "로그아웃 다시 하기" : "계정 삭제"}</Button>
    <ErrorText error={error} />
  </div>;
}
