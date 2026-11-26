"use client";

import { useEffect, useRef, useState } from "react";
import { cx, Input } from "@/ui/shared";
import { cardColor } from "@/domain/shared/palette";
import { useRepositories } from "@/application/repositories";

import { PERSONALITIES, SWATCHES, AUTO_COLOR, validColor } from "@/domain/ad-create/look";
import { StylePicker } from "./style-picker";
import type { LookValue } from "@/domain/ad-create/types";

/**
 * 이번 광고의 말투와 카드 색. 말투는 다음 광고의 기본값으로 기억된다. 색은 기본이 자동(표지 사진에서 뽑음).
 * @param photoUrls 올린 제품 사진 주소. 자동 색 미리보기와 어울리는 색 추천에 쓰고, 사진에서 직접 찍을 수도 있다
 * @param lastColor 지난번 광고에서 고른 색 (브랜드에 기억됨). 있으면 바로 고를 수 있게 보여준다
 */
export function LookPicker({
  value,
  onChange,
  photoUrls = [],
  lastColor,
}: {
  value: LookValue;
  onChange: (v: LookValue) => void;
  photoUrls?: string[];
  lastColor?: string | null;
}) {
  const { photoColors: { autoCardColor, extractPalette } } = useRepositories();
  const set = (patch: Partial<LookValue>) => onChange({ ...value, ...patch });
  const [suggested, setSuggested] = useState<string[]>([]);
  /** 자동으로 두면 카드에 쓰일 색 (첫 사진 기준 예상). undefined는 아직 계산 중 */
  const [predicted, setPredicted] = useState<string | null | undefined>(undefined);
  // 서명 주소는 만료 시각이 바뀌므로 경로만 비교한다
  const key = photoUrls.map((u) => u.split("?")[0]).join("|");

  useEffect(() => {
    if (photoUrls.length === 0) return;
    let live = true;
    extractPalette(photoUrls).then((colors) => live && setSuggested(colors));
    autoCardColor(photoUrls[0]).then((c) => live && setPredicted(c));
    return () => {
      live = false;
    };
    // 사진이 바뀔 때만 다시 뽑는다
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [key]);

  function pick(color: string) {
    onChange({ ...value, color: cardColor(color).color });
  }
  const auto = value.color === AUTO_COLOR;
  // 사진이 없거나 색이 없는 사진이면 서버는 기본 남색을 쓴다
  const autoShown = photoUrls.length === 0 || predicted === null ? DEFAULT_COLOR : predicted;
  return (
    <div className="space-y-5">
      <StylePicker value={value.cardStyle ?? "AUTO"} onChange={(cardStyle) => set({ cardStyle })} />
      <div>
        <p className="mb-2 text-sm font-semibold">말투</p>
        <div className="flex flex-wrap gap-2">
          {PERSONALITIES.map((p) => (
            <button
              type="button"
              key={p}
              onClick={() => set({ tone: p })}
              className={cx("rounded-full border px-3 py-1.5 text-sm", value.tone === p ? "border-accent bg-tint font-semibold text-accent-strong" : "border-line bg-surface")}
            >
              {p}
            </button>
          ))}
        </div>
        <div className="mt-3 flex gap-5 text-sm">
          <label className="flex items-center gap-2">
            <input type="checkbox" checked={value.honorific} onChange={(e) => set({ honorific: e.target.checked })} /> 존댓말
          </label>
          <label className="flex items-center gap-2">
            <input type="checkbox" checked={value.emoji} onChange={(e) => set({ emoji: e.target.checked })} /> 이모지 (캡션)
          </label>
        </div>
      </div>
      <div>
        <p className="mb-2 text-sm font-semibold">카드 색</p>
        <button
          type="button"
          onClick={() => set({ color: AUTO_COLOR })}
          aria-pressed={auto}
          className={cx(
            "mb-3 flex items-center gap-2.5 rounded-full border py-1.5 pr-4 pl-1.5 text-sm",
            auto ? "border-accent bg-tint font-semibold text-accent-strong" : "border-line bg-surface",
          )}
        >
          <span className="h-7 w-7 rounded-full border-2 border-white" style={{ background: autoShown ?? "transparent" }} />
          자동
          <span className={cx("text-xs font-normal", auto ? "text-accent-strong/80" : "text-muted")}>
            {photoUrls.length === 0 ? "사진을 올리면 사진에 어울리는 색으로" : predicted === null ? "사진에 색이 적어 기본 남색" : "표지 사진에서 뽑은 색"}
          </span>
        </button>
        {suggested.length > 0 && (
          <div className="mb-3">
            <p className="mb-1.5 text-xs text-muted">올린 사진에 어울리는 색</p>
            <div className="flex flex-wrap gap-2">
              {suggested.map((c) => {
                const card = cardColor(c);
                return (
                  <button
                    type="button"
                    key={c}
                    title={card.adjusted ? "글자가 잘 보이게 조금 어둡게 맞춘 색" : "사진에서 뽑은 색"}
                    aria-label={`사진에서 뽑은 색 ${card.color}`}
                    onClick={() => pick(c)}
                    style={{ background: card.color }}
                    className={cx("h-9 w-9 rounded-full border-2", value.color === card.color ? "border-accent ring-2 ring-accent/30" : "border-white")}
                  />
                );
              })}
            </div>
          </div>
        )}
        <div className="flex flex-wrap items-center gap-2">
          {lastColor && validColor(lastColor) && !SWATCHES.some((s) => s.hex === lastColor.toUpperCase()) && (
            <button
              type="button"
              title="지난번 색"
              aria-label={`지난번 색 ${lastColor}`}
              onClick={() => set({ color: lastColor.toUpperCase() })}
              style={{ background: lastColor }}
              className={cx("h-9 w-9 rounded-full border-2", value.color === lastColor.toUpperCase() ? "border-accent ring-2 ring-accent/30" : "border-white")}
            />
          )}
          {SWATCHES.map((s) => (
            <button
              type="button"
              key={s.hex}
              title={s.name}
              aria-label={s.name}
              onClick={() => set({ color: s.hex })}
              style={{ background: s.hex }}
              className={cx("h-9 w-9 rounded-full border-2", value.color === s.hex ? "border-accent ring-2 ring-accent/30" : "border-white")}
            />
          ))}
          <input
            type="color"
            aria-label="직접 고르기"
            value={auto ? (autoShown ?? DEFAULT_COLOR) : value.color}
            onChange={(e) => set({ color: e.target.value.toUpperCase() })}
            className="h-9 w-12 rounded-lg border border-line"
          />
          <Input
            value={value.color}
            placeholder="자동"
            onChange={(e) => set({ color: e.target.value.toUpperCase() })}
            maxLength={7}
            className="max-w-28"
            aria-label="색 코드"
          />
        </div>
        {photoUrls.length > 0 && <PhotoEyedropper urls={photoUrls} onPick={pick} selectedColor={value.color} />}
        <p className="mt-1.5 text-xs text-muted">글자가 잘 안 보이는 색은 자동으로 어둡게 바뀌어요.</p>
      </div>
    </div>
  );
}

const DEFAULT_COLOR = "#1F2A44";

/** 사진 위를 눌러 색 고르기 (브라우저 기본 스포이트는 사파리·파이어폭스에서 안 되므로 직접 만든다) */
function PhotoEyedropper({ urls, onPick, selectedColor }: { urls: string[]; onPick: (hex: string) => void; selectedColor: string }) {
  const { photoColors: { loadImage, colorAt } } = useRepositories();
  const [open, setOpen] = useState(false);
  const [index, setIndex] = useState(0);
  const [hover, setHover] = useState<string | null>(null);
  const [failed, setFailed] = useState(false);
  const [loadedUrl, setLoadedUrl] = useState<string | null>(null);
  const canvas = useRef<HTMLCanvasElement>(null);
  const url = urls[Math.min(index, urls.length - 1)];

  useEffect(() => {
    if (!open || !canvas.current) return;
    let live = true;
    setFailed(false);
    setHover(null);
    setLoadedUrl(null);
    loadImage(url)
      .then((img) => {
        if (!live || !canvas.current) return;
        const c = canvas.current;
        const scale = Math.min(1, 480 / img.naturalWidth, 480 / img.naturalHeight);
        c.width = Math.round(img.naturalWidth * scale);
        c.height = Math.round(img.naturalHeight * scale);
        c.getContext("2d")!.drawImage(img, 0, 0, c.width, c.height);
        setLoadedUrl(url);
      })
      .catch(() => live && setFailed(true));
    return () => {
      live = false;
    };
  }, [open, url, loadImage]);

  function at(e: React.PointerEvent<HTMLCanvasElement>) {
    const r = e.currentTarget.getBoundingClientRect();
    return colorAt(e.currentTarget, (e.clientX - r.left) / r.width, (e.clientY - r.top) / r.height);
  }

  if (!open) {
    return (
      <button type="button" onClick={() => setOpen(true)} className="mt-2 text-sm font-semibold text-accent">
        사진에서 색 찍기
      </button>
    );
  }
  const shown = loadedUrl === url && hover ? cardColor(hover) : null;
  return (
    <div className="mt-3 min-w-0 max-w-full space-y-2 rounded-xl border border-line bg-wash p-3">
      <div className="flex items-center justify-between">
        <p className="text-sm font-semibold">사진을 눌러 색을 골라요</p>
        <button type="button" className="text-sm text-muted" onClick={() => setOpen(false)}>
          닫기
        </button>
      </div>
      {urls.length > 1 && (
        <div className="grid grid-cols-4 gap-2 sm:grid-cols-6" role="group" aria-label="색을 고를 사진">
          {urls.map((u, i) => (
            <button key={`${u}-${i}`} type="button" aria-label={`${i + 1}번 사진에서 색 고르기`}
              aria-pressed={i === Math.min(index, urls.length - 1)} onClick={() => { setIndex(i); setHover(null); }}
              className={cx("min-w-0 overflow-hidden rounded-lg border-2", i === Math.min(index, urls.length - 1) ? "border-accent" : "border-transparent opacity-60")}>
              {/* eslint-disable-next-line @next/next/no-img-element -- 서명된 주소 */}
              <img src={u} alt="" className="h-12 w-full object-cover" />
            </button>
          ))}
        </div>
      )}
      {failed && <p className="text-sm text-warn">사진에서 색을 읽지 못했어요. 위의 색 고르기를 써주세요.</p>}
      {!failed && loadedUrl !== url && <p className="text-sm text-muted" role="status">사진을 불러오는 중이에요.</p>}
      <div className="flex min-w-0 justify-center">
        <canvas
          ref={canvas}
          aria-label="사진을 눌러 카드 색 고르기"
          className={cx("block h-auto max-h-80 w-auto max-w-full cursor-crosshair touch-none rounded-lg", (failed || loadedUrl !== url) && "invisible pointer-events-none")}
          onPointerMove={(e) => { if (loadedUrl === url) setHover(at(e)); }}
          onPointerLeave={() => setHover(null)}
          onPointerDown={(e) => {
            if (loadedUrl !== url) return;
            const c = at(e);
            setHover(c);
            onPick(c);
          }}
        />
      </div>
      <div className="flex flex-wrap gap-x-4 gap-y-2 text-xs text-muted">
        <p className="flex items-center gap-2">
          <span className="h-4 w-4 shrink-0 rounded-full border border-line" style={{ background: shown && hover ? hover : "transparent" }} />
          가리키는 색: {shown && hover ? hover : "사진 위를 가리켜 주세요"}
        </p>
        <p className="flex items-center gap-2" aria-live="polite">
          <span className="h-4 w-4 shrink-0 rounded-full border border-line" style={{ background: validColor(selectedColor) ? selectedColor : "transparent" }} />
          고른 카드 색: {validColor(selectedColor) ? selectedColor : "아직 고르지 않았어요"}
        </p>
      </div>
      <p className="text-xs text-muted">
        {shown ? `누르면 카드에는 ${shown.color}로 쓰여요${shown.adjusted ? " (글자가 잘 보이게 어둡게 맞춘 색)" : ""}` : "사진을 누르면 그 색이 카드 색이 돼요."}
      </p>
    </div>
  );
}
