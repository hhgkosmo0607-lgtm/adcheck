"use client";

import { useState } from "react";
import { copyDraft, key } from "@/domain/shared/copy-draft";
export { CAPTION_MAX, HASHTAG_MAX, len, key } from "@/domain/shared/copy-draft";
import { useRepositories } from "../repositories";
import { ApiError } from "../shared/api-error";
import type { ContentView, Problem } from "../shared/types";

export type Rejection = { problems: Problem[]; warnings: Problem[] };
function rejection(err: unknown): Rejection | null {
  if (!(err instanceof ApiError) || err.status !== 422 || !err.body || typeof err.body !== "object") return null;
  const b = err.body as Partial<Rejection>;
  return { problems: b.problems ?? [], warnings: b.warnings ?? [] };
}

export function useCopyEditor(content: ContentView, onSaved: (message: string, keepOpen: boolean) => void) {
  const repositories = useRepositories();
  const cards = content.cards ?? [];
  const [drafts, setDrafts] = useState<Record<string, string>>({});
  const [caption, setCaption] = useState(content.caption ?? "");
  const [tags, setTags] = useState((content.hashtags ?? []).join(" "));
  const [coverOption, setCoverOption] = useState<number | undefined>(undefined);
  const [busy, setBusy] = useState<string | null>(null);
  const [error, setError] = useState<unknown>(null);
  const [rejected, setRejected] = useState<Rejection | null>(null);

  const { original, value, tagList, changedSlots, captionChanged, tagsChanged, dirty, overLimit, changes } =
    copyDraft(content, drafts, caption, tags);

  const flagged = new Set([...(rejected?.problems ?? []), ...(rejected?.warnings ?? [])].map((p) => key(p.card ?? 0, p.slot ?? "")));

  async function save(acceptWarnings: boolean) {
    setBusy("save");
    setError(null);
    try {
      const r = await repositories.content.edit({ id: content.id! }, {
        ...changes,
        acceptWarnings,
        coverOption,
      });
      onSaved(`고친 문장으로 v${r.version}을 만들었어요`, false);
    } catch (err) {
      const rej = rejection(err);
      setRejected(rej);
      if (!rej) setError(err);
    } finally {
      setBusy(null);
    }
  }

  async function rewrite(card: number, instruction: string) {
    setBusy(`ai-${card}`);
    setError(null);
    setRejected(null);
    try {
      const r = await repositories.content.rewrite({ id: content.id! }, { card, instruction });
      onSaved(`${card}번 카드를 AI가 다시 써서 v${r.version}을 만들었어요`, true);
    } catch (err) {
      setError(err);
    } finally {
      setBusy(null);
    }
  }

  return { cards, drafts, setDrafts, caption, setCaption, tags, setTags, setCoverOption, busy, error, rejected, setRejected, original, value, tagList, changedSlots, captionChanged, tagsChanged, dirty, overLimit, flagged, save, rewrite };
}
