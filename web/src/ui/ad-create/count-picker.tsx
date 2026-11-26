"use client";

import { DEFAULT_CARDS, recommendedCards } from "@/domain/ad-create/composition";
import { cx } from "@/ui/shared";

/**
 * 카드 장수 고르기. 추천(장점 수에 맞춤) 또는 3장부터 인스타그램 최대 10장까지.
 * 줄이면 덜 중요한 가운데 카드부터 빠지고(표지·핵심 장점·구매 안내는 남음), 늘리면 장점 카드가 더해진다.
 */
export function CountPicker({
  value,
  min,
  max,
  onChange,
  photoCount,
  factCount,
  factLabel = "장점",
  topic = false,
  autoCount,
}: {
  /** null이면 추천: 장점 수에 맞춰 만든다 */
  value: number | null;
  min: number;
  max: number;
  onChange: (n: number | null) => void;
  /** 올린 사진 수. 카드는 사진 한 장에 한 카드라 사진보다 카드가 많으면 글만 있는 카드가 늘어난다 */
  photoCount: number;
  /** 장점(사실) 수. 카드가 많아도 쓸 사실이 적으면 같은 말이 반복된다 */
  factCount: number;
  factLabel?: string;
  topic?: boolean;
  autoCount?: number;
}) {
  const counts = Array.from({ length: max - min + 1 }, (_, i) => min + i);
  const auto = autoCount ?? recommendedCards(min, factCount);
  const shown = value ?? (factCount >= 2 ? auto : DEFAULT_CARDS);
  return (
    <div>
      <div className="flex flex-wrap items-center gap-2">
        <button
          type="button"
          onClick={() => onChange(null)}
          aria-pressed={value === null}
          className={cx(
            "h-10 rounded-full border px-4 text-[15px]",
            value === null ? "border-accent bg-tint font-semibold text-accent-strong" : "border-line bg-surface",
          )}
        >
          추천{value === null && (autoCount !== undefined || factCount >= 2) ? ` ${auto}장` : ""}
        </button>
        {counts.map((n) => (
          <button
            type="button"
            key={n}
            onClick={() => onChange(n)}
            aria-pressed={value === n}
            className={cx(
              "h-10 min-w-10 rounded-full border px-3 text-[15px]",
              value === n ? "border-accent bg-tint font-semibold text-accent-strong" : "border-line bg-surface",
            )}
          >
            {n}
          </button>
        ))}
        <span className="ml-1 text-sm text-muted">장</span>
      </div>
      {autoCount === undefined && <p className="mt-2 text-sm text-muted">
        {topic ? "표지 → 주제 내용 → 관련 제품(선택) → 핵심 정리로 만들어요. 인스타그램은 최대 10장까지 올릴 수 있어요." : shown <= 4
          ? "짧게: 표지 · 핵심 장점 · 구매 안내 위주로 만들어요."
          : shown >= 9
            ? "길게: 장점 카드가 늘어요. 사진도 그만큼 있어야 밋밋하지 않아요."
            : "표지와 구매 안내는 항상 들어가요. 인스타그램은 최대 10장까지 올릴 수 있어요."}
        {factCount > 0 && (value ?? 0) - 2 > factCount && (
          <span className="text-warn"> {factLabel}이 {factCount}개라 뒤쪽 카드는 같은 말이 반복될 수 있어요. {factLabel}을 더 적어주세요.</span>
        )}
        {photoCount > 0 && photoCount < shown - 2 && (
          <span className="text-warn"> 사진 {photoCount}장이라 글만 있는 카드가 많아져요.</span>
        )}
      </p>}
    </div>
  );
}
