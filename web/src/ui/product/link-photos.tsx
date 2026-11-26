"use client";

import { useRepositories } from "@/application/repositories";
import { useState } from "react";
import { Button, cx, ErrorText } from "@/ui/shared";

type Candidate = { url: string; width: number; height: number };

/**
 * 판매 링크에서 사진 가져오기. 후보를 보여주고, 고른 것만 저장한다.
 * 남의 쇼핑몰 사진을 가져다 쓰면 저작권 문제가 되므로 "내 상품 사진" 확인을 먼저 받는다.
 */
/** @param max 더 가져올 수 있는 장수 (제품 사진 한도에서 남은 것, 한 번에 최대 8장) */
export function LinkPhotos({ productId, hasLink, onImported, max = 8 }: { productId: string; hasLink: boolean; onImported: () => void; max?: number }) {
  const repositories = useRepositories();
  const [open, setOpen] = useState(false);
  const [own, setOwn] = useState(false);
  const [busy, setBusy] = useState<"find" | "save" | null>(null);
  const [candidates, setCandidates] = useState<Candidate[] | null>(null);
  const [picked, setPicked] = useState<Set<string>>(new Set());
  const [note, setNote] = useState<string | null>(null);
  const [error, setError] = useState<unknown>(null);

  const pickMax = Math.min(8, max);

  if (!hasLink) return null;

  async function find() {
    setBusy("find");
    setError(null);
    try {
      const r = await repositories.product.findPhotos({ id: productId }, { ownPhotos: own });
      const list = (r.candidates ?? []) as Candidate[];
      setCandidates(list);
      // 기본으로 앞쪽 4장 선택 (대표 이미지가 앞에 온다)
      setPicked(new Set(list.slice(0, Math.min(4, pickMax)).map((c) => c.url)));
      setNote(r.note ?? null);
    } catch (err) {
      setError(err);
    } finally {
      setBusy(null);
    }
  }

  async function save() {
    setBusy("save");
    setError(null);
    try {
      const r = await repositories.product.importPhotos({ id: productId }, { ownPhotos: own, urls: [...picked] });
      if ((r.failures?.length ?? 0) > 0 && (r.assetIds?.length ?? 0) === 0) {
        setError(new Error(r.failures![0]));
      } else {
        setOpen(false);
        setCandidates(null);
        setPicked(new Set());
        onImported();
      }
    } catch (err) {
      setError(err);
    } finally {
      setBusy(null);
    }
  }

  if (!open) {
    return (
      <Button variant="secondary" className="w-full" onClick={() => setOpen(true)}>
        판매 링크에서 사진 가져오기
      </Button>
    );
  }

  return (
    <div className="space-y-3 rounded-2xl border border-line bg-surface p-4">
      <div className="flex items-center justify-between">
        <p className="font-semibold">판매 링크에서 사진 가져오기</p>
        <button type="button" className="text-sm text-muted" onClick={() => setOpen(false)}>
          닫기
        </button>
      </div>

      <label className="flex items-start gap-2 text-sm">
        <input type="checkbox" className="mt-0.5 h-4 w-4" checked={own} onChange={(e) => setOwn(e.target.checked)} />
        <span>내가 판매하는 상품의 사진이에요. 남의 쇼핑몰 사진은 가져올 수 없어요.</span>
      </label>

      {candidates === null ? (
        <Button className="w-full" busy={busy === "find"} disabled={!own} onClick={find}>
          {busy === "find" ? "사진을 찾는 중…" : "사진 찾기"}
        </Button>
      ) : (
        <>
          {candidates.length > 0 && (
            <div className="grid grid-cols-3 gap-2 sm:grid-cols-4">
              {candidates.map((c) => {
                const on = picked.has(c.url);
                return (
                  <button
                    key={c.url}
                    type="button"
                    onClick={() =>
                      setPicked((prev) => {
                        const next = new Set(prev);
                        if (next.has(c.url)) next.delete(c.url);
                        else if (next.size < pickMax) next.add(c.url);
                        return next;
                      })
                    }
                    className={cx("relative overflow-hidden rounded-xl border-2", on ? "border-accent" : "border-transparent opacity-70")}
                  >
                    {/* eslint-disable-next-line @next/next/no-img-element -- 남의 서버 사진 미리보기. 주소를 숨기려고 referrer를 보내지 않는다 */}
                    <img src={c.url} alt="" referrerPolicy="no-referrer" className="aspect-square w-full object-cover" />
                    {on && <span className="absolute top-1 right-1 rounded-full bg-ink px-1.5 text-xs text-white">✓</span>}
                  </button>
                );
              })}
            </div>
          )}
          {note && <p className="rounded-xl bg-warn/5 px-3 py-2 text-sm text-warn">{note}</p>}
          <div className="flex gap-2">
            <Button variant="secondary" onClick={() => setCandidates(null)} disabled={busy === "save"}>
              다시 찾기
            </Button>
            <Button className="flex-1" busy={busy === "save"} disabled={picked.size === 0} onClick={save}>
              {picked.size}장 가져오기
            </Button>
          </div>
        </>
      )}
      <ErrorText error={error} />
    </div>
  );
}
