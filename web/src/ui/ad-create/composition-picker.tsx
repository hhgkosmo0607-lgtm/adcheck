"use client";

import { cx } from "@/ui/shared";
import { TEMPLATE } from "@/domain/shared/labels";
import type { Genre, Template } from "@/application/shared/types";
import { separateScreens, layoutAvailable } from "@/domain/ad-create/options";
import type { AdOptions } from "@/domain/ad-create/types";
import { AD_EXAMPLES, exampleGenre } from "@/domain/ad-create/ad-example-data";
import { CREATIVE_EXAMPLE_COPY, MIXED_EXAMPLES } from "@/domain/ad-create/creative-example-data";
import { CreativeExampleCard } from "./creative-example-card";
import { AdExampleCards } from "./ad-example-cards";

import { isMixed, isPhotoOnly, resolveTemplate } from "@/domain/ad-create/composition";

const CHOICES: Template[] = ["FASHION_LOOK", "PRODUCT_INTRO", "INFO", "PHOTO_ONLY", "MIXED"];

const EXAMPLES: Record<Template, { flow: string }> = {
  MIXED: { flow: "표지 → 특징(소개) → 사진 → 특징(정보) → 생활 장면 → 특징(룩북) → 상세 정보 → 후기·혜택 → 구매" },
  PRODUCT_INTRO: { flow: "표지 → 고민 → 제품 → 특징 → 사용법 → 구매" },
  FASHION_LOOK: { flow: "표지 → 룩·핏 → 소재 → 디테일 → 사이즈·컬러 → 구매" },
  APP_SHOWCASE: { flow: "표지 → 문제 → 해결 화면 → 기능 → 체험" },
  INFO: { flow: "표지 → 알아두면 좋은 정보 → 제품 연결 → 구매" },
  PHOTO_ONLY: { flow: "표지(브랜드·제품명) → 사진만. 사진 수만큼 2~10장, 캡션·해시태그는 AI가 써요" },
};
const LAYOUTS = [
  { id: "OVERLAY", label: "사진 위에 글" },
  { id: "SEPARATE", label: "사진과 글 따로" },
] as const;

/** 구성·글 배치를 고르면 같은 영역의 예시가 바로 바뀐다. 실제 생성 결과와 구분해 표시한다. */
export function CompositionPicker({ template, onTemplateChange, layout, onLayoutChange, genre, photoOnlyAvailable = true, photoCount }: {
  template: Template;
  onTemplateChange: (t: Template) => void;
  layout: AdOptions["textLayout"];
  onLayoutChange: (l: AdOptions["textLayout"]) => void;
  genre: Genre | null;
  /** 사진만은 제품 하나일 때만 (서버 규칙과 같음) */
  photoOnlyAvailable?: boolean;
  photoCount?: number;
}) {
  const resolved = resolveTemplate(template, genre);
  const example = EXAMPLES[resolved];
  const mixed = isMixed(resolved);
  const kind = exampleGenre(genre, resolved);
  const photoOnly = isPhotoOnly(resolved);
  return (
    <div className="rounded-2xl border border-line bg-surface p-4">
      <p className="mb-2 font-semibold">구성</p>
      <div className="grid grid-cols-2 gap-2 sm:grid-cols-4" role="group" aria-label="광고 구성">
        {CHOICES.filter((t) => photoOnlyAvailable || !(isPhotoOnly(t) || isMixed(t))).map((t) => {
          const value = resolveTemplate(t, genre);
          const selected = resolved === value;
          return (
            <button key={t} type="button" aria-pressed={selected} onClick={() => onTemplateChange(value)}
              className={cx("rounded-xl border px-3 py-2.5 text-sm", selected ? "border-accent bg-tint font-semibold text-accent-strong" : "border-line bg-wash hover:border-accent")}>
              {t === "PRODUCT_INTRO" ? "소개형" : TEMPLATE[t]}
            </button>
          );
        })}
      </div>
      {photoOnly && photoCount !== undefined && photoCount < 2 && <p className="mt-2 text-sm text-bad">사진만 구성은 사진이 2장 이상 필요해요. 아래 제품 사진을 더 올려 주세요.</p>}
      {!photoOnly && !mixed && <>
      <p className="mb-2 mt-4 text-sm font-semibold">사진·글 배치</p>
      <div className="flex flex-wrap gap-2" role="group" aria-label="사진과 글 배치">
        {LAYOUTS.map((l) => (
          <button key={l.id} type="button" aria-pressed={layout === l.id} disabled={!layoutAvailable(genre, l.id)}
            onClick={() => onLayoutChange(l.id)}
            className={cx("rounded-full border px-3 py-2 text-sm disabled:opacity-40", layout === l.id ? "border-accent bg-tint font-semibold text-accent-strong" : "border-line bg-wash hover:border-accent")}>
            {l.label}
          </button>
        ))}
      </div>
      {separateScreens(genre) && <p className="mt-2 text-xs text-muted">앱 광고는 화면 캡처가 잘 보이도록 글과 나눠 배치해요.</p>}
      </>}
      <div className="mt-4" aria-live="polite" aria-atomic="true">
        <p className="text-sm font-semibold">{TEMPLATE[resolved]} · 구성 예시</p>
        <p className="mb-3 mt-1 text-xs text-muted">{example.flow}</p>
        {mixed ? <>
          <p className="mb-2 text-xs text-muted">가상 제품으로 만든 모양 예시예요. 실제 자료에 따라 카드가 빠지고 특징 수가 달라져요.</p>
          <div className="grid grid-cols-2 gap-3 sm:grid-cols-3">
            {MIXED_EXAMPLES.map(item => <div key={item.id}>
              <CreativeExampleCard direction={item.id} series={AD_EXAMPLES[kind]} copy={CREATIVE_EXAMPLE_COPY[kind]} alt={`${item.name} 가상 예시, 실제 생성 결과 아님`} />
              <p className="mt-1 text-xs">{item.name}</p>
            </div>)}
          </div>

        </> : <AdExampleCards genre={genre} template={resolved} layout={layout} />}
      </div>

    </div>
  );
}
