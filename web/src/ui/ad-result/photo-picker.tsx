"use client";

import { useRepositories } from "@/application/repositories";
import { useEffect, useState } from "react";
import { Button, Chip, cx, ErrorText, Spinner } from "@/ui/shared";
import { useLoad } from "@/application/shared/use-load";
import { CARD_ROLE } from "@/domain/shared/labels";
import type { ContentView, PhotoChoice } from "@/application/shared/types";

/**
 * 카드 사진 바꾸기. 사진이 들어간 카드를 고르고 이 제품의 사진(AI가 뺀 사진 포함) 중 하나를 누르면,
 * 문장·디자인은 그대로 두고 그 카드만 새 사진으로 다시 그려 새 버전을 만든다. 이전 버전은 그대로 남는다.
 * 글만 있는 카드는 사진을 넣으면 카드 모양이 바뀌어서 고를 수 없다.
 */
export function PhotoPicker({
  content,
  card,
  onCard,
  onSaved,
  onClose,
}: {
  content: ContentView;
  /** 고른 카드 번호 (왼쪽 미리보기도 이 카드로 넘긴다) */
  card: number | null;
  onCard: (card: number) => void;
  onSaved: (message: string) => void;
  onClose: () => void;
}) {
  const repositories = useRepositories();
  const choices = useLoad(
    () => repositories.content.photoChoices({ id: content.id! }),
    [content.id],
  );
  const [busy, setBusy] = useState<string | null>(null);
  const [error, setError] = useState<unknown>(null);

  const photos = choices.data ?? [];
  // 카드 번호 → 지금 들어간 사진
  const inCard = new Map<number, PhotoChoice>();
  for (const p of photos) for (const c of p.cards ?? []) inCard.set(c, p);
  const photoCards = (content.cards ?? []).filter((c) => inCard.has(c.index!));
  const selected = card != null && inCard.has(card) ? card : (photoCards[0]?.index ?? null);
  const textOnly = (content.cards?.length ?? 0) - photoCards.length;

  // 처음에는 첫 사진 카드를 고른 것으로: 왼쪽 미리보기도 그 카드로 넘긴다
  useEffect(() => {
    if (selected != null && selected !== card) onCard(selected);
  }, [selected, card, onCard]);

  async function change(photo: PhotoChoice) {
    if (selected == null) return;
    setBusy(photo.id!);
    setError(null);
    try {
      const r = await repositories.content.changePhoto({ id: content.id! }, { card: selected, photoId: photo.id! });
      onSaved(`${selected}번 카드 사진을 바꿔서 v${r.version}을 만들었어요`);
    } catch (err) {
      setError(err);
    } finally {
      setBusy(null);
    }
  }

  return (
    <div className="space-y-4">
      <div className="flex items-center justify-between">
        <div>
          <h2 className="text-lg font-bold">사진 바꾸기</h2>
          <p className="text-sm text-muted">사진을 누르면 그 카드를 다시 그려 새 버전을 만들어요. 지금 버전(v{content.version})은 그대로 남아요.</p>
        </div>
        <Button variant="secondary" onClick={onClose} disabled={!!busy}>
          닫기
        </Button>
      </div>

      {choices.loading ? (
        <p className="flex items-center gap-2 text-sm text-muted">
          <Spinner small /> 사진 불러오는 중…
        </p>
      ) : choices.error ? (
        <ErrorText error={choices.error} />
      ) : photoCards.length === 0 ? (
        <p className="rounded-2xl border border-dashed border-line px-4 py-8 text-center text-sm text-muted">
          사진이 들어간 카드가 없어요. 사진은 사진이 있는 카드에서만 바꿀 수 있어요.
        </p>
      ) : (
        <>
          <section className="rounded-2xl border border-line bg-surface p-4">
            <p className="mb-2 font-semibold">바꿀 카드</p>
            <div className="flex flex-wrap gap-2 pb-1">
              {photoCards.map((c) => (
                <button
                  key={c.index}
                  type="button"
                  disabled={!!busy}
                  onClick={() => onCard(c.index!)}
                  aria-pressed={c.index === selected}
                  aria-label={`${c.index}번 카드 ${CARD_ROLE[c.role ?? ""] ?? ""}`}
                  className={cx(
                    "shrink-0 rounded-lg border-2 p-0.5 text-left disabled:opacity-60",
                    c.index === selected ? "border-accent" : "border-transparent hover:border-line",
                  )}
                >
                  {/* eslint-disable-next-line @next/next/no-img-element -- 서명된 주소 */}
                  <img src={c.imageUrl} alt="" className="h-20 w-16 rounded-md object-cover" />
                  <span className="mt-1 block text-center text-xs">
                    {c.index}번 <span className="text-muted">{CARD_ROLE[c.role ?? ""] ?? ""}</span>
                  </span>
                </button>
              ))}
            </div>
            {textOnly > 0 && <p className="mt-2 text-xs text-muted">글만 있는 카드 {textOnly}장은 사진을 넣을 수 없어요.</p>}
          </section>

          <section className="rounded-2xl border border-line bg-surface p-4">
            <p className="mb-1 font-semibold">{selected}번 카드에 넣을 사진</p>
            {/* 렌더러가 표지 사진으로 자동 색을 뽑고 글 카드의 흐린 배경을 깔아서, 표지만은 다른 카드도 같이 바뀐다 */}
            {selected === 1 && (
              <p className="mb-2 text-sm text-muted">표지 사진을 바꾸면 글 카드의 흐린 배경과 자동 색도 새 표지에 맞춰 바뀌어요.</p>
            )}
            {photos.length < 2 && (
              <p className="mb-2 text-sm text-muted">다른 사진이 없어요. 제품 화면에서 사진을 더 올리면 바꿀 수 있어요.</p>
            )}
            <ul className="grid grid-cols-2 gap-2 sm:grid-cols-3">
              {photos.map((p) => {
                const allowed = p.allowedCards?.includes(selected!) ?? true;
                const current = p.cards?.includes(selected!) ?? false;
                const others = (p.cards ?? []).filter((c) => c !== selected);
                return (
                  <li key={p.id}>
                    <button
                      type="button"
                      disabled={!allowed || current || !!busy}
                      onClick={() => void change(p)}
                      aria-label={current ? "지금 사진" : `이 사진으로 바꾸기${p.name ? ` (${p.name})` : ""}`}
                      className={cx(
                        "relative block w-full overflow-hidden rounded-xl border-2 text-left",
                        current ? "border-accent" : "border-line hover:border-accent",
                        (!allowed || (busy && busy !== p.id)) && "opacity-50",
                      )}
                    >
                      {/* eslint-disable-next-line @next/next/no-img-element -- 서명된 주소 */}
                      <img src={p.url} alt={p.name ?? ""} className="aspect-square w-full bg-wash object-cover" />
                      {busy === p.id && (
                        <span className="absolute inset-0 flex items-center justify-center bg-surface/70">
                          <Spinner />
                        </span>
                      )}
                      <span className="flex flex-wrap gap-1 p-1.5">
                        {current && <Chip tone="accent">지금 사진</Chip>}
                        {others.length > 0 && <Chip>{others.join("·")}번 카드에 씀</Chip>}
                        {p.excludedReason && <Chip tone="warn">AI가 뺀 사진</Chip>}
                        {!current && others.length === 0 && !p.excludedReason && <Chip>안 쓴 사진</Chip>}
                      </span>
                      {!allowed && <span className="block px-1.5 pb-1.5 text-xs text-muted">이 카드의 제품 사진이 아니에요</span>}
                      {p.excludedReason && <span className="line-clamp-2 px-1.5 pb-1.5 text-xs text-muted">{p.excludedReason}</span>}
                    </button>
                  </li>
                );
              })}
            </ul>
            {busy && <p className="mt-3 text-sm text-muted">카드를 새 사진으로 다시 그리는 중이에요 (10~30초)</p>}
          </section>
        </>
      )}

      <ErrorText error={error} />
    </div>
  );
}
