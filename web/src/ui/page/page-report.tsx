"use client";

import { findingsOf, findingTarget, fixLabel, reportSummary, ruleLabel, severityLabel, suggestionPatch } from "@/domain/page/review";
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
    <Card>
      <div className="flex flex-wrap items-center gap-2">
        <h2 className="text-lg font-bold">검수표</h2>
        <Chip tone={summary.passed ? "ok" : "bad"}>{summary.passed ? "통과" : "실패"}</Chip>
      </div>
      <p className={cx("mt-1 text-[15px] font-semibold", summary.passed ? "text-ok" : "text-bad")}>{summary.title}</p>
      <p className="text-sm text-muted">{summary.detail}</p>
      {findings.length > 0 && (
        <ul className="mt-4 space-y-3">
          {findings.map((finding, i) => {
            const severity = severityLabel(finding);
            const target = findingTarget(page, finding);
            const fixable = finding.suggest && suggestionPatch(page, finding);
            return (
              <li key={i} className="border-t border-line pt-3">
                <div className="flex flex-wrap items-center gap-2">
                  <Chip tone={severity.tone}>{severity.label}</Chip>
                  <span className="text-sm font-semibold">{ruleLabel(finding.rule)}</span>
                </div>
                {finding.message && <p className="mt-1.5 text-sm">{finding.message}</p>}
                {finding.found && <p className="mt-1 text-sm text-muted">걸린 말: “{finding.found}”</p>}
                {(target || fixable) && (
                  <div className="mt-2 flex flex-wrap gap-2">
                    {target && (
                      <Button variant="secondary" size="sm" onClick={() => onShow(target)}>본문에서 보기</Button>
                    )}
                    {fixable && (
                      <Button variant="secondary" size="sm" disabled={busy} onClick={() => onFix(finding)}>{fixLabel(finding.suggest!)}</Button>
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
