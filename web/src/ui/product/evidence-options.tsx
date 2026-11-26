"use client";

import { useRepositories } from "@/application/repositories";
import { useLoad } from "@/application/shared/use-load";
import type { Genre } from "@/application/shared/types";

/** 서버와 같은 근거 값을 넣고, 이어서 직접 고칠 수 있다. */
export function EvidenceOptions({ genre, onSelect }: { genre?: Genre | null; onSelect: (value: string) => void }) {
  const repositories = useRepositories();
  const genres = useLoad(() => repositories.genre.list());
  const options = genres.data?.find(g => g.id === (genre ?? "GOODS"))?.evidenceOptions ?? [];
  return <div className="mb-2 flex flex-wrap gap-1" role="group" aria-label="근거 고르기">
    {options.map(value => <button key={value} type="button" className="rounded-full border border-line px-2 py-1 text-xs text-muted hover:text-ink" onClick={() => onSelect(value)}>{value}</button>)}
  </div>;
}
