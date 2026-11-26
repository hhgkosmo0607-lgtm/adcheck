import type { mixedFlow } from "@/domain/ad-create/mixed-flow";

/** 실제 순서·부족 자료·장수로 빠진 카드를 표시한다. */
export function MixedCardsSummary({ flow, onNavigate }: { flow: ReturnType<typeof mixedFlow>; onNavigate: (role: string) => void }) {
  return <div className="mt-4 space-y-3" aria-live="polite">
              <p className="font-semibold">이렇게 {flow.count}장으로 만들어요</p>
              <ol className="flex flex-wrap gap-2" aria-label="실제 카드 순서">
                {flow.order.map((card, i) => <li key={i} className="rounded-lg border border-line px-3 py-2 text-sm">{i + 1}. {card.label}</li>)}
              </ol>
              {flow.addable.length > 0 && <>
                <p className="font-semibold">더 넣을 수 있는 카드</p>
                <ul className="space-y-2">{flow.addable.map(card => <li key={card.role} className="flex flex-wrap items-center gap-2 text-sm">
                  <span>{card.label} — {card.how}</span>
                  <button type="button" className="rounded-lg border border-line px-3 py-2" onClick={() => onNavigate(card.role)}>{card.label} 입력으로 이동</button>
                </li>)}</ul>
              </>}
              {flow.trimmed.length > 0 && <p className="text-sm text-muted">{flow.count}장을 고르셔서 빠졌어요: {flow.trimmed.map(card => card.label).join(" · ")}</p>}
            </div>;
}
