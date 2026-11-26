"use client";

import { Card, cx, Spinner } from "@/ui/shared";
import { STAGE } from "@/domain/shared/labels";

// 디자인은 AI가 카드 디자인을 짤 때만 지나간다 (이전 디자인을 다시 쓰면 사진 → 렌더링으로 바로 넘어감)
const STEPS = ["PLAN", "COPY", "REVIEW", "PHOTO", "DESIGN", "RENDER"];

export function Progress({ status, stage }: { status?: string; stage?: string }) {
  const current = status === "QUEUED" || !stage ? -1 : STEPS.indexOf(stage);
  return (
    <Card>
      <div className="mb-5 flex items-center gap-3">
        <Spinner />
        <div>
          <p className="font-bold">{status === "QUEUED" ? "곧 시작해요" : `${STAGE[stage ?? ""] ?? "제작"} 중이에요`}</p>
          <p className="text-sm text-muted">보통 3~5분 걸려요. 이 화면을 닫아도 계속 만들어요.</p>
        </div>
      </div>
      <ol className="grid grid-cols-6 gap-1.5">
        {STEPS.map((s, i) => (
          <li key={s} className="text-center">
            <div className={cx("h-1.5 rounded-full", i < current ? "bg-accent" : i === current ? "animate-pulse bg-accent" : "bg-line")} />
            <span className={cx("mt-2 block text-xs", i <= current ? "font-semibold text-ink" : "text-muted")}>{STAGE[s]}</span>
          </li>
        ))}
      </ol>
    </Card>
  );
}
