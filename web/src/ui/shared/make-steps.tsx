"use client";

import Link from "next/link";
import { stepLinks, type MakeStep } from "@/domain/make/make";
import { cx } from "@/ui/shared";

/**
 * 만들기의 단계 표시: 1 제품 → 2 내용 구성 → 3 결과물. 지나온 단계는 눌러서 돌아갈 수 있다.
 * 만들기 1·2단계(ui/make)와 결과 화면(ui/page)이 같이 쓴다.
 */
export function MakeSteps({ current, productId }: { current: MakeStep; productId?: string | null }) {
  return (
    <nav aria-label="만들기 단계" className="mb-6 sm:mb-8">
      <ol className="flex items-center gap-1.5 text-sm sm:gap-2 sm:text-[15px]">
        {stepLinks(current, productId).map((s, i) => {
          const body = (
            <>
              <span className={cx(
                "flex h-6 w-6 shrink-0 items-center justify-center rounded-full text-xs font-bold",
                s.state === "now" ? "bg-accent text-accent-ink" : s.state === "done" ? "bg-tint text-accent-strong" : "bg-wash text-muted",
              )}>{s.step}</span>
              <span className={cx("whitespace-nowrap", s.state === "now" ? "font-bold text-ink" : s.state === "done" ? "font-semibold text-accent-strong" : "text-muted")}>{s.label}</span>
            </>
          );
          return (
            <li key={s.step} className="flex min-w-0 items-center gap-1.5 sm:gap-2" aria-current={s.state === "now" ? "step" : undefined}>
              {i > 0 && <span aria-hidden="true" className="h-px w-3 shrink-0 bg-line sm:w-8" />}
              {s.href
                ? <Link href={s.href} className="flex min-h-10 items-center gap-1.5 rounded-lg hover:underline sm:gap-2" aria-label={`${s.step}단계 ${s.label}(으)로 돌아가기`}>{body}</Link>
                : <span className="flex min-h-10 items-center gap-1.5 sm:gap-2">{body}</span>}
            </li>
          );
        })}
      </ol>
    </nav>
  );
}
