"use client";

import { Suspense, useRef, useState } from "react";
import { useSearchParams } from "next/navigation";
import { useRepositories } from "@/application/repositories";
import { useLoad } from "@/application/shared/use-load";
import { aiConnectionDescription, aiConnectionResult, aiConnectionView } from "@/domain/account/ai-connection";
import { Button, Card, ErrorText, Spinner } from "@/ui/shared";
import { useConfirm } from "@/ui/shared/confirm";

export default function AiConnectionPage() {
  return <Suspense fallback={<Spinner />}><AiConnectionPanel /></Suspense>;
}

export function AiConnectionPanel() {
  const { account, browser } = useRepositories();
  const params = useSearchParams();
  const { data, loading, error, reload } = useLoad(() => account.aiConnections(), [params.toString()]);
  const confirm = useConfirm();
  const [busy, setBusy] = useState(false);
  const [failure, setFailure] = useState<unknown>(null);
  const working = useRef(false);
  const view = aiConnectionView(data ?? []);
  const result = aiConnectionResult(params.get("result"), params.get("message"));

  async function act(disconnect: boolean) {
    if (working.current) return;
    working.current = true;
    setBusy(true);
    setFailure(null);
    try {
      if (disconnect) {
        if (!await confirm({ title: "OpenRouter 연결을 끊을까요?", message: "앞으로 애드체크 기본 AI로 만들어요.", confirmLabel: "연결 끊기", danger: true })) return;
        await account.disconnectAi();
        await reload();
      } else {
        const { url } = await account.connectAi();
        if (!url) throw new Error("연결 주소를 받지 못했어요. 다시 시도해 주세요.");
        browser.navigate(url);
      }
    } catch (e) { setFailure(e); }
    finally { working.current = false; setBusy(false); }
  }

  return <div className="max-w-xl space-y-4">
    <h1 className="text-2xl font-bold tracking-tight sm:text-[28px]">AI 연결 설정</h1>
    <p className="text-[15px] text-muted">{aiConnectionDescription}</p>
    {result && <p role="status" className="rounded-lg border border-line bg-wash p-3 text-sm">{result}</p>}
    <ErrorText error={failure ?? error} />
    <Card className="space-y-4">
      <h2 className="text-lg font-bold">OpenRouter</h2>
      {loading ? <Spinner /> : error ? <Button variant="secondary" onClick={reload}>다시 불러오기</Button> : <>
        <p>{view.title}</p>
        {view.guidance && <p className="text-sm text-muted">{view.guidance}</p>}
        <div className="flex flex-wrap gap-2">
          <Button busy={busy} onClick={() => act(false)}>{view.connected ? "다시 연결" : "OpenRouter 연결"}</Button>
          {view.connected && <Button variant="secondary" disabled={busy} onClick={() => act(true)}>연결 끊기</Button>}
        </div>
      </>}
    </Card>
  </div>;
}
