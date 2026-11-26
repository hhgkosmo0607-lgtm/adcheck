"use client";

import { useRepositories } from "@/application/repositories";
import { useState } from "react";
import { cx } from "@/ui/shared";
import { useLoad } from "@/application/shared/use-load";
import type { Genre } from "@/application/shared/types";
import { GenreExamples } from "./genre-examples";

/**
 * 광고 장르 고르기. value가 null이면 아직 안 고른 상태 (제품에 기억된 장르가 없을 때 미리 고르지 않는다). 장르마다 바이럴이 되는 방식이 달라서, 카드 구성·문구 방식·글자 크기가 함께 바뀐다.
 * 준비 중인 장르는 눌러 보면 이유를 알려준다.
 */
export function GenrePicker({ value, onChange, showExamples = true, hint }: { value: Genre | null; onChange: (g: Genre) => void; showExamples?: boolean; hint?: string }) {
  const repositories = useRepositories();
  const genres = useLoad(() => repositories.genre.list(), []);
  const [why, setWhy] = useState<string | null>(null);
  const list = genres.data ?? [];
  const current = list.find((g) => g.id === value);

  return (
    <div>
      <div className="flex flex-wrap gap-2">
        {list.map((g) => (
          <button
            type="button"
            key={g.id}
            onClick={() => {
              if (g.available) {
                setWhy(null);
                onChange(g.id as Genre);
              } else {
                setWhy(`${g.label}: ${g.notReady}`);
              }
            }}
            className={cx(
              "rounded-full border px-4 py-2 text-[15px]",
              value === g.id ? "border-accent bg-tint font-semibold text-accent-strong" : "border-line bg-surface",
              !g.available && "text-muted/70",
            )}
          >
            {g.label}
            {!g.available && <span className="ml-1 text-xs">· 준비 중</span>}
          </button>
        ))}
      </div>
      {why ? (
        <p className="mt-2 rounded-xl bg-warn/5 px-3 py-2 text-sm text-warn">{why}</p>
      ) : (
        <p className="mt-2 text-sm text-muted">
          {hint ?? (current ? current.hint?.replaceAll("장점", "특징") : "어떤 광고인지 골라 주세요. 장르마다 카드 구성과 문구 방식이 달라져요.")}
        </p>
      )}
      {showExamples && current?.available && value && <GenreExamples genre={value} label={current.label ?? ""} />}
    </div>
  );
}
