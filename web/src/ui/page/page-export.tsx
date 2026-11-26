"use client";

import { usePageExport } from "@/application/page/use-page-export";
import { EXPORT_BLOCKED, exportChoices } from "@/domain/page/page";
import type { PageView } from "@/domain/page/types";
import { Button, Card, ErrorText } from "@/ui/shared";

/** 내보내기 단추. 검수를 통과하지 못했으면 단추를 막고 이유를 보여 준다. */
export function PageExport({ page }: { page: PageView }) {
  const { blocked, busy, done, error, run } = usePageExport(page);
  return (
    <Card>
      <h2 className="mb-3 text-lg font-bold">내보내기</h2>
      <div className="flex flex-wrap gap-2">
        {exportChoices(page.kind).map((choice, i) => (
          <Button key={choice.action} variant={i === 0 ? "primary" : "secondary"} disabled={blocked || (busy !== null && busy !== choice.action)}
            busy={busy === choice.action} onClick={() => void run(choice)}>
            {choice.label}
          </Button>
        ))}
      </div>
      {blocked && <p className="mt-3 text-sm text-bad">{EXPORT_BLOCKED}</p>}
      {!blocked && done && <p className="mt-3 text-sm text-ok">{done}</p>}
      {error != null && <div className="mt-3"><ErrorText error={error} /></div>}
    </Card>
  );
}
