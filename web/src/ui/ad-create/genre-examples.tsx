import type { Genre } from "@/application/shared/types";

/** 장르별 예시 카드 (web/public/examples/{폴더}/1~3.jpg). 오늘 시험으로 만든 광고 카드이고 브랜드는 가상이다 */
const EXAMPLES: Partial<Record<Genre, { folder: string; brand: string }>> = {
  GOODS: { folder: "goods", brand: "하루공방" },
  FASHION: { folder: "fashion", brand: "포근" },
  BEAUTY: { folder: "beauty", brand: "결" },
  APP: { folder: "app", brand: "Briefly" },
};

/**
 * "이렇게 만들어져요": 고른 장르로 만든 광고 예시 카드 3장. 결과물을 먼저 보고 장르를 고르게 한다.
 * 폰에서는 옆으로 넘기는 작은 카드, 넓은 화면에서는 한 줄. 실제 결과물로 오해하지 않게 카드마다 '예시' 표시.
 */
export function GenreExamples({ genre, label }: { genre: Genre; label: string }) {
  const ex = EXAMPLES[genre];
  if (!ex) return null;
  return (
    <div className="mt-3">
      <p className="mb-2 text-xs text-muted">
        이렇게 만들어져요 · 예시 광고 (가상 브랜드 {ex.brand})
      </p>
      <div className="grid grid-cols-3 gap-2 pb-1">
        {[1, 2, 3].map((n) => (
          <div key={`${genre}-${n}`} className="relative min-w-0">
            {/* eslint-disable-next-line @next/next/no-img-element -- 작은 정적 예시 이미지 */}
            <img
              src={`/examples/${ex.folder}/${n}.jpg`}
              alt={`${label} 광고 예시 ${n}번째 카드 (가상 브랜드 ${ex.brand}, 실제 결과물 아님)`}
              width={540}
              height={675}
              loading="lazy"
              decoding="async"
              className="aspect-[4/5] w-full rounded-xl border border-line object-cover"
            />
            <span className="absolute left-1.5 top-1.5 rounded-full bg-black/60 px-2 py-0.5 text-[11px] font-semibold text-white">
              예시
            </span>
          </div>
        ))}
      </div>
    </div>
  );
}
