"use client";

import { cx } from "@/ui/shared";
import { CARD_STYLES } from "@/domain/ad-create/look";
import type { CardStyle } from "@/domain/ad-create/types";

/** 분위기 견본과 선택 상태. 견본은 실제 생성 결과가 아니다. */
export function StylePicker({ value, onChange }: { value: CardStyle; onChange: (value: CardStyle) => void }) {
  return (
      <fieldset>
        <legend className="mb-2 text-sm font-semibold">분위기</legend>
        <div className="grid grid-cols-3 gap-2 sm:grid-cols-6">
          {CARD_STYLES.map((s) => (
            <button type="button" key={s.value} aria-pressed={value === s.value}
              onClick={() => onChange(s.value)}
              className={cx("rounded-lg border p-2 text-sm", value === s.value ? "border-accent ring-1 ring-accent" : "border-line")}>
              <span aria-hidden="true" className="mb-2 flex aspect-[4/5] flex-col justify-end rounded p-2 text-left text-ink" style={{ background: s.color, fontFamily: s.font }}>
                <span className="mb-auto h-1/2 rounded bg-white/50" />
                <span style={{ fontWeight: s.value === "BOLD" ? 900 : 500 }}>{s.sample}</span>
                <span className="mt-1 h-px w-2/3 bg-current opacity-40" />
              </span>
              {s.label}
            </button>
          ))}
        </div>
        <p className="mt-2 text-xs text-muted">자동은 요청 글·말투·목적·장르에 맞춰 골라요. 견본은 분위기를 보여주는 예시예요.</p>
      </fieldset>
  );
}
