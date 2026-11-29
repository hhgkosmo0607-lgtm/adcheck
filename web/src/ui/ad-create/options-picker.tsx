"use client";

import type { ReactNode } from "react";
import { cx } from "@/ui/shared";
import type { Genre } from "@/application/shared/types";

import { separateScreens, layoutAvailable } from "@/domain/ad-create/options";
import type { AdOptions } from "@/domain/ad-create/types";
/**
 * 광고 옵션: 사진 쓰는 방식, 글 배치, 가격 표시. (누끼·배경 지우기는 보류 중이라 고르지 않는다) 기본은 지금처럼 AI가 알아서 하고,
 * 바꾸면 브랜드에 기억돼 다음 광고의 기본값이 된다.
 */
export function OptionsPicker({ value, onChange, genre, showTextLayout = true, showPrice = true, showPhotoUse = true }: { value: AdOptions; onChange: (v: AdOptions) => void; genre: Genre | null; showTextLayout?: boolean; showPrice?: boolean; showPhotoUse?: boolean }) {
  const set = (patch: Partial<AdOptions>) => onChange({ ...value, ...patch });
  // 앱·서비스 광고의 사진은 화면 캡처라 배경을 지우지 않고, 글은 늘 캡처와 나눠 쓴다
  const app = separateScreens(genre);
  return (
    <div className="space-y-5">
      {showPhotoUse && <Row title="사진" hint={value.photoUse === "ALL" ? "올린 사진을 모두 써요. 사진 수에 맞춰 카드가 늘어나요 (최대 10장)" : "AI가 선명하고 문장에 맞는 사진을 골라요"}>
        <Choice selected={value.photoUse === "AUTO"} onClick={() => set({ photoUse: "AUTO" })}>AI가 골라 쓰기</Choice>
        <Choice selected={value.photoUse === "ALL"} onClick={() => set({ photoUse: "ALL" })}>올린 사진 전부</Choice>
      </Row>}
      {showTextLayout && <Row title="글 배치" hint={app ? "앱 광고는 화면 캡처와 글을 늘 나눠서 보여 줘요" : undefined}>
        <Choice selected={value.textLayout === "OVERLAY"} onClick={() => set({ textLayout: "OVERLAY" })} disabled={!layoutAvailable(genre, "OVERLAY")}>사진 위에 글</Choice>
        <Choice selected={value.textLayout === "SEPARATE"} onClick={() => set({ textLayout: "SEPARATE" })}>사진과 글 따로</Choice>
      </Row>}
      {showPrice && <Row title="가격">
        <Choice selected={value.showPrice} onClick={() => set({ showPrice: true })}>마지막 카드에 넣기</Choice>
        <Choice selected={!value.showPrice} onClick={() => set({ showPrice: false })}>넣지 않기</Choice>
      </Row>}
      {/* 제품 사진 배경 지우기(누끼)는 보류 중: 서버 코드만 있고 화면에서는 고르지 않는다 (adcheck.cutout.enabled) */}
    </div>
  );
}

function Row({ title, hint, children }: { title: string; hint?: string; children: ReactNode }) {
  return (
    <div>
      <p className="mb-2 text-sm font-semibold">{title}</p>
      <div className="flex flex-wrap gap-2">{children}</div>
      {hint && <p className="mt-1.5 text-xs text-muted">{hint}</p>}
    </div>
  );
}

function Choice({ selected, onClick, disabled, children }: { selected: boolean; onClick: () => void; disabled?: boolean; children: ReactNode }) {
  return (
    <button
      type="button"
      onClick={onClick}
      disabled={disabled}
      aria-pressed={selected}
      className={cx(
        "rounded-full border px-3.5 py-1.5 text-sm disabled:opacity-40",
        selected ? "border-accent bg-tint font-semibold text-accent-strong" : "border-line bg-surface hover:border-accent",
      )}
    >
      {children}
    </button>
  );
}
