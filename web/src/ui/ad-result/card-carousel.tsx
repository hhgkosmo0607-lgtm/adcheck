"use client";

import { useEffect, useRef, useState } from "react";
import { cx } from "@/ui/shared";
import { CARD_ROLE } from "@/domain/shared/labels";
import type { CardView } from "@/application/shared/types";

/** 카드 넘겨보기. 폰에서는 손가락으로, PC에서는 화살표로 넘긴다. */
/** @param bare 테두리 없이 (인스타 게시물 틀 안에 넣을 때) @param focus 이 번호의 카드로 넘긴다 (바깥에서 카드를 골랐을 때) */
export function CardCarousel({ cards, bare, focus }: { cards: CardView[]; bare?: boolean; focus?: number | null }) {
  const track = useRef<HTMLDivElement>(null);
  const [index, setIndex] = useState(0);

  useEffect(() => {
    const el = track.current;
    const i = cards.findIndex((c) => c.index === focus);
    if (!el || i < 0) return;
    el.scrollTo({ left: i * el.clientWidth, behavior: "smooth" });
  }, [focus, cards]);

  function go(i: number) {
    const el = track.current;
    if (!el) return;
    const next = Math.max(0, Math.min(cards.length - 1, i));
    el.scrollTo({ left: next * el.clientWidth, behavior: "smooth" });
  }

  return (
    <div className="relative">
      <div
        ref={track}
        onScroll={(e) => setIndex(Math.round(e.currentTarget.scrollLeft / e.currentTarget.clientWidth))}
        className={cx("flex snap-x snap-mandatory overflow-x-auto bg-surface [scrollbar-width:none]", !bare && "rounded-2xl border border-line")}
      >
        {cards.map((c) => (
          <div key={c.index} className="w-full shrink-0 snap-center">
            {/* eslint-disable-next-line @next/next/no-img-element -- 서명된 주소 */}
            <img src={c.imageUrl} alt={`${c.index}번 카드 · ${CARD_ROLE[c.role ?? ""] ?? ""}`} className="aspect-[4/5] w-full object-cover" />
          </div>
        ))}
      </div>
      <button
        aria-label="이전 카드"
        onClick={() => go(index - 1)}
        disabled={index === 0}
        className="absolute left-2 top-1/2 hidden h-9 w-9 -translate-y-1/2 rounded-full bg-white/90 shadow disabled:opacity-0 sm:block"
      >
        ‹
      </button>
      <button
        aria-label="다음 카드"
        onClick={() => go(index + 1)}
        disabled={index === cards.length - 1}
        className="absolute right-2 top-1/2 hidden h-9 w-9 -translate-y-1/2 rounded-full bg-white/90 shadow disabled:opacity-0 sm:block"
      >
        ›
      </button>
      <div className="mt-3 flex justify-center gap-1.5">
        {cards.map((c, i) => (
          <button
            key={c.index}
            aria-label={`${i + 1}번 카드`}
            onClick={() => go(i)}
            className={cx("h-1.5 rounded-full transition-all", i === index ? "w-5 bg-accent" : "w-1.5 bg-line")}
          />
        ))}
      </div>
    </div>
  );
}
