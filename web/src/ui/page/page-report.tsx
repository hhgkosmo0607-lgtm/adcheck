"use client";

import { findingTarget, findingsOf, fixLabel, reportSummary, ruleLabel, severityLabel, suggestionPatch } from "@/domain/page/page";
import type { PageFinding, PageView } from "@/domain/page/types";
import { Button, Card, Chip, cx } from "@/ui/shared";

/** 검수표: 통과/실패 요약과 걸린 곳. 본문으로 이동하고, 바꿀 값이 있으면 바로 고친다. */
export function PageReport({ page, busy, onShow, onFix }: {
  page: PageView;
  /** 고치는 중이면 단추를 막는다 */
  busy: boolean;
  onShow: (target: string) => void;
  onFix: (finding: PageFinding) => void;
}) {
  const summary = reportSummary(page);
  const findings = findingsOf(page);
  return (
    <Card className={cx(!summary.passed && "border-bad/30")}>
      <div className="flex flex-wrap items-center gap-2">
        <h2 className="text-lg font-bold">검수</h2>
        <Chip tone={summary.passed ? "ok" : "bad"}>{summary.passed ? "통과" : "실패"}</Chip>
      </div>
      <p className={cx("mt-1 font-semibold", summary.passed ? "text-ok" : "text-bad")}>{summary.title}</p>
      <p className="text-sm text-muted">{summary.detail}</p>
      {findings.length > 0 && (
        <ul className="mt-4 space-y-3">
          {findings.map((finding, i) => {
            const severity = severityLabel(finding);
            const target = findingTarget(page, finding);
            const fixable = finding.suggest && suggestionPatch(page, finding);
            return (
              <li key={i} className="rounded-xl border border-line p-3">
                <div className="flex flex-wrap items-center gap-2">
                  <Chip tone={severity.tone}>{severity.label}</Chip>
                  <span className="text-sm font-semibold">{ruleLabel(finding.rule)}</span>
                </div>
                {finding.message && <p className="mt-1.5 text-sm">{finding.message}</p>}
                {finding.found && <p className="mt-1 text-sm text-muted">걸린 말: “{finding.found}”</p>}
                {(target || fixable) && (
                  <div className="mt-2 flex flex-wrap gap-2">
                    {target && (
                      <Button variant="secondary" className="px-3 py-1.5 text-sm" onClick={() => onShow(target)}>본문에서 보기</Button>
                    )}
                    {fixable && (
                      <Button className="px-3 py-1.5 text-sm" disabled={busy} onClick={() => onFix(finding)}>{fixLabel(finding.suggest!)}</Button>
                    )}
                  </div>
                )}
              </li>
            );
          })}
        </ul>
      )}
    </Card>
  );
}
