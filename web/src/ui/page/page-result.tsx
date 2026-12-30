"use client";

import { useState } from "react";
import { usePageEditor } from "@/application/page/use-page-editor";
import { firstFixTarget, reportCounts, reviewLinkLabel } from "@/domain/page/review";
import type { PageView } from "@/domain/page/types";
import { Button, Card, Chip, ErrorText } from "@/ui/shared";
import { PageBody } from "./page-body";
import { PageExport } from "./page-export";
import { PageReport } from "./page-report";

const REPORT_ID = "page-report";

/** 다 만든 글 하나: 본문 보기·고치기, 검수 결과와 내보내기, 검수표. 결과 화면(`/pages/{id}`)과 만들기 결과 탭이 같이 쓴다. */
export function PageResult({ page, onChanged }: { page: PageView; onChanged: (page: PageView) => void }) {
  const editor = usePageEditor(page, onChanged);
  const [highlight, setHighlight] = useState<string | null>(null);
  const dropped = page.dropped ?? [];
  const counts = reportCounts(page);

  function show(target: string) {
    setHighlight(target);
    document.getElementById(target)?.scrollIntoView({ behavior: "smooth", block: "center" });
  }
  /** 고쳐야 할 첫 문장으로. 본문에 자리가 없으면 검수표로 */
  function showFixes() {
    const target = firstFixTarget(page);
    if (target) show(target);
    else document.getElementById(REPORT_ID)?.scrollIntoView({ behavior: "smooth", block: "start" });
  }

  // 넓은 화면: 본문(왼쪽) + 검수·내보내기(오른쪽, 스크롤해도 따라온다).
  // 좁은 화면: 검수 상태·내보내기 → 본문 → 검수표 순서로 한 단.
  return (
    <div className="flex flex-col gap-5 xl:grid xl:grid-cols-[minmax(0,1fr)_22rem] xl:items-start xl:gap-6">
      <div className="contents xl:sticky xl:top-6 xl:col-start-2 xl:row-start-1 xl:block xl:max-h-[calc(100dvh-3rem)] xl:space-y-5 xl:overflow-y-auto">
        <Card className="order-1">
          <a href={`#${REPORT_ID}`} className="inline-flex min-h-9 items-center text-sm font-semibold text-accent underline md:hidden">
            {reviewLinkLabel(counts)}
          </a>
          <div className="hidden flex-wrap items-center gap-2 md:flex">
            <h2 className="mr-1 text-lg font-bold">검수 결과</h2>
            {counts.passed && <Chip tone="ok">통과</Chip>}
            {counts.fails > 0 && <Chip tone="bad">고쳐야 함 {counts.fails}</Chip>}
            {counts.checks > 0 && <Chip tone="warn">확인 권장 {counts.checks}</Chip>}
            {!counts.passed && counts.fails === 0 && <Chip tone="bad">실패</Chip>}
          </div>
          {!counts.passed && (
            <div className="mt-3">
              <p className="text-sm text-muted">자료나 금지 표현을 바로잡았다면, 글은 그대로 두고 지금 자료로 다시 검수할 수 있어요.</p>
              <Button variant="secondary" size="sm" className="mt-2" disabled={editor.busy !== null} busy={editor.busy === "recheck"}
                onClick={() => void editor.recheck()}>다시 검수</Button>
            </div>
          )}
          <div className="mt-4 border-t border-line pt-4">
            <PageExport page={page} onShowFixes={showFixes} onRefused={() => void editor.refresh()} />
          </div>
        </Card>
        <div id={REPORT_ID} className="order-3 scroll-mt-20">
          <PageReport page={page} busy={editor.busy !== null} onShow={show} onFix={finding => void editor.applyFix(finding)} />
        </div>
      </div>
      <div className="order-2 min-w-0 space-y-5 xl:col-start-1 xl:row-start-1">
        {editor.error != null && <ErrorText error={editor.error} />}
        <PageBody page={page} highlight={highlight} actions={editor} />
        {dropped.length > 0 && (
          <Card>
            <details>
              <summary className="text-[15px] font-semibold">글에 넣지 않은 문장 {dropped.length}개</summary>
              <p className="mt-2 text-sm text-muted">자료에서 근거를 찾지 못해 뺀 문장이에요.</p>
              <ul className="mt-3 space-y-3">
                {dropped.map((d, i) => (
                  <li key={i} className="border-t border-line pt-3 text-sm">
                    <p className="text-muted line-through">{d.text}</p>
                    <p className="mt-1">이유: {d.reason}</p>
                  </li>
                ))}
              </ul>
            </details>
          </Card>
        )}
      </div>
    </div>
  );
}
