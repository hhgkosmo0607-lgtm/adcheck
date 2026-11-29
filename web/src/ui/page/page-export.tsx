"use client";

import { usePageExport } from "@/application/page/use-page-export";
import { EXPORT_BLOCKED, exportChoices } from "@/domain/page/export";
import type { PageView } from "@/domain/page/types";
import { Button, ErrorText } from "@/ui/shared";

/**
 * 내보내기 단추. 검수를 통과하지 못했으면 단추를 막고, 이유와 "고칠 곳 보기"를 바로 옆에 둔다.
 * 카드 없이 그려서 검수 상태 카드 안에 넣는다.
 */
export function PageExport({ page, onShowFixes, onRefused }: { page: PageView; onShowFixes?: () => void; onRefused?: () => void }) {
  const { blocked, busy, done, error, run } = usePageExport(page, onRefused);
  return (
    <div>
      <h2 className="mb-3 text-[15px] font-bold">내보내기</h2>
      {blocked && (
        <div className="mb-3 rounded-lg border border-bad/20 bg-bad/5 px-3 py-2.5">
          <p className="text-sm text-bad">{EXPORT_BLOCKED}</p>
          {onShowFixes && <Button variant="secondary" size="sm" className="mt-2" onClick={onShowFixes}>고칠 곳 보기</Button>}
        </div>
      )}
      <div className="flex flex-wrap gap-2">
        {exportChoices(page.kind).map((choice, i) => (
          <Button key={choice.action} variant={i === 0 ? "primary" : "secondary"} disabled={blocked || (busy !== null && busy !== choice.action)}
            busy={busy === choice.action} onClick={() => void run(choice)}>
            {choice.label}
          </Button>
        ))}
      </div>
      {!blocked && done && <p role="status" className="mt-3 text-sm text-ok">{done}</p>}
      {error != null && <div className="mt-3"><ErrorText error={error} /></div>}
    </div>
  );
}
