"use client";

import { useRepositories } from "@/application/repositories";
import { useEffect, useId, useRef, useState } from "react";
import { cx, ErrorText, Spinner } from "@/ui/shared";
import { LinkPhotos } from "./link-photos";
import type { Genre, PhotoView, Template } from "@/application/shared/types";
import { TEMPLATE } from "@/domain/shared/labels";
import { isPhotoOnly } from "@/domain/ad-create/composition";
import { isCover, movePhoto, sameOrder } from "@/domain/product/photo-order";
import { useSortable } from "@/ui/shared/use-sortable";
import { photoGuide, photoPreparation } from "@/domain/ad-create/photo-guide";
import { watchPhotoAnalysis } from "@/application/product/photo-analysis";
import { uploadPhotos } from "@/application/product/upload-photos";
import { PHOTO_UPLOAD_HINT } from "@/domain/product/photo-upload";

/**
 * 사진 올리기. 휴대폰 갤러리에서 여러 장을 한 번에 고른다. 새 사진은 맨 뒤에 붙는다.
 * 맨 앞 사진이 대표(표지). 끌어 놓으면(마우스·터치, 키보드는 ←/→) 순서를 바로 저장한다.
 * 종류(제품 전체·디테일·사용 장면)는 서버 AI가 붙이므로 화면에 보여 주지 않는다.
 * 제품당 limit장까지 (서버가 정함, 기본 15). AI가 그 안에서 광고에 맞는 사진을 고른다. 다 차면 올리기를 막는다.
 */
export function PhotoPicker({
  productId,
  photos,
  onChange,
  hasLink,
  limit = 15,
  genre,
  template,
  textLayout = "AUTO",
  guideInitiallyOpen = false,
}: {
  productId: string;
  photos: PhotoView[];
  onChange: () => void;
  /** 제품에 판매 링크가 있으면 링크에서 사진을 가져올 수 있다 */
  hasLink?: boolean;
  /** 제품당 사진 수 한도 (서버 ProductDetail.photoLimit) */
  limit?: number;
  /** 장르가 있으면 표지용 사진 예시를 맞춰 보여 준다 */
  genre?: Genre | null;
  /** 광고 제작에서는 선택한 구성과 글 배치에 맞춰 촬영 안내도 바꾼다 */
  template?: Template | null;
  textLayout?: "AUTO" | "OVERLAY" | "SEPARATE";
  guideInitiallyOpen?: boolean;
}) {
  const repositories = useRepositories();
  const input = useRef<HTMLInputElement>(null);
  const guideId = useId();
  const [chosenGuideOpen, setGuideOpen] = useState<boolean | null>(null);
  const guideOpen = chosenGuideOpen ?? (guideInitiallyOpen || photos.length === 0);
  const guide = photoGuide(genre, template, textLayout);
  const [uploading, setUploading] = useState(0);
  const [uploadingBatch, setUploadingBatch] = useState(false);
  const [error, setError] = useState<unknown>(null);
  const [notice, setNotice] = useState<string | null>(null);
  // 옮긴 순서를 먼저 보여 준다. 다시 읽은 사진 목록(photos)이 오면 그것을 쓴다
  const [moved, setMoved] = useState<{ base: PhotoView[]; list: PhotoView[] } | null>(null);
  const [saving, setSaving] = useState(false);
  const [announce, setAnnounce] = useState("");
  const shown = moved && moved.base === photos ? moved.list : photos;
  const left = Math.max(0, limit - photos.length);

  useEffect(() => watchPhotoAnalysis(photos, onChange), [productId, photos, onChange]);

  async function upload(files: FileList | null) {
    if (!files?.length || uploadingBatch || saving) return;
    setError(null);
    setNotice(null);
    // 한도를 넘게 고르면 앞에서부터 남은 장수만 올린다
    const all = Array.from(files);
    const list = all.slice(0, left);
    if (all.length > list.length) setNotice(`사진은 ${limit}장까지라 ${list.length}장만 올렸어요`);
    if (list.length === 0) return;
    setUploading(list.length);
    setUploadingBatch(true);
    try {
      await uploadPhotos(repositories.product, productId, list, () => setUploading((n) => n - 1));
    } catch (err) {
      setError(err);
    } finally {
      setUploading(0);
      setUploadingBatch(false);
      if (input.current) input.current.value = "";
      onChange();
    }
  }

  async function move(from: number, to: number) {
    if (saving || uploadingBatch) return;
    const next = movePhoto(shown, from, to);
    if (sameOrder(next.map((p) => p.id!), shown.map((p) => p.id!))) return;
    setError(null);
    setMoved({ base: photos, list: next });
    setSaving(true);
    setAnnounce(`${to + 1}번째로 옮겼어요${isCover(to) ? ". 이 사진이 대표(표지)예요" : ""}`);
    try {
      await repositories.product.reorderPhotos({ id: productId }, { photoIds: next.map((p) => p.id!) });
      onChange();
    } catch (err) {
      setError(err);
      setMoved(null);
    } finally {
      setSaving(false);
    }
  }

  async function remove(p: PhotoView) {
    try {
      await repositories.product.removePhoto({ id: productId, photoId: p.id! });
      onChange();
    } catch (err) {
      setError(err);
    }
  }

  const sortable = useSortable(shown, (from, to) => void move(from, to), saving || uploadingBatch);

  return (
    <div className="space-y-2">
      <div className="grid grid-cols-3 gap-2 sm:grid-cols-5">
        {sortable.order.map(({ item: p, i: original }, i) => (
          <figure
            key={p.id}
            {...sortable.itemProps(i, original)}
            aria-label={`${i + 1}번째 사진${isCover(i) ? " (대표)" : ""}. 끌어서 순서를 바꾸세요`}
            className={cx(
              "relative cursor-grab overflow-hidden rounded-xl border bg-line/30 outline-none focus-visible:ring-2 focus-visible:ring-accent active:cursor-grabbing",
              isCover(i) ? "border-accent" : "border-line",
              sortable.dragging === original && "scale-95 opacity-60 shadow-lg",
            )}
          >
            {/* eslint-disable-next-line @next/next/no-img-element -- 서명된 주소 */}
            <img src={p.url} alt={p.originalName ?? ""} draggable={false} className="pointer-events-none aspect-square w-full object-cover" />
            {p.analysisStatus === "PENDING" && (
              <span className="absolute bottom-1.5 left-1.5 rounded-full bg-ink px-2 py-0.5 text-xs text-white" role="status">분석 중</span>
            )}
            {isCover(i) && (
              <span className="absolute top-1.5 left-1.5 rounded-full bg-ink px-2 py-0.5 text-xs font-semibold text-white">대표</span>
            )}
            <button
              type="button"
              aria-label="사진 빼기"
              disabled={uploadingBatch || saving}
              onClick={() => remove(p)}
              className="absolute top-1.5 right-1.5 h-6 w-6 rounded-full bg-black/55 text-sm leading-6 text-white"
            >
              ×
            </button>
          </figure>
        ))}
        {left > 0 && (
        <button
          type="button"
          disabled={uploadingBatch || saving}
          onClick={() => input.current?.click()}
          className="flex aspect-square flex-col items-center justify-center gap-1 rounded-xl border border-dashed border-line text-muted hover:border-accent hover:text-ink"
        >
          {uploadingBatch ? (
            <>
              <Spinner small />
              <span className="text-xs">{uploading > 0 ? `${uploading}장 남음` : "순서 저장 중"}</span>
            </>
          ) : (
            <>
              <span className="text-2xl leading-none">+</span>
              <span className="text-xs">사진 올리기</span>
            </>
          )}
        </button>
        )}
      </div>
      <p className="text-xs text-muted">{PHOTO_UPLOAD_HINT}</p>
      <p className="sr-only" aria-live="polite">{announce}</p>
      <input ref={input} type="file" accept="image/jpeg,image/png,image/webp" multiple hidden onChange={(e) => upload(e.target.files)} />
      <p className="text-xs text-muted">
        <span className={left === 0 ? "font-semibold text-ink" : ""}>
          {photos.length}/{limit}장{left === 0 ? " · 다 찼어요. 안 쓰는 사진을 빼면 더 올릴 수 있어요" : ""}
        </span>{" "}
        · {photoPreparation(genre, template)} {template && isPhotoOnly(template) ? "이 순서대로 카드가 돼요." : "AI가 이 중에서 카드 글에 맞는 사진을 골라요."} 맨 앞 사진이 표지가 돼요. 끌어서 순서를 바꾸세요. 직접 찍은 실제 사진만 써요.
      </p>
      <div className="rounded-xl border border-line p-3 text-xs">
        <button
          type="button"
          aria-expanded={guideOpen}
          aria-controls={guideId}
          onClick={() => setGuideOpen(!guideOpen)}
          className="flex w-full items-center justify-between text-left font-semibold text-ink"
        >
          찍으면 좋은 사진
          <span className="font-normal text-muted">{guideOpen ? "접기" : "펼치기"}</span>
        </button>
        <div id={guideId} hidden={!guideOpen} className="mt-2">
          {template && <p className="mb-2 font-medium text-ink">{TEMPLATE[template]}에 맞는 사진</p>}
          <ul className="list-disc space-y-1 pl-4 text-muted">
            {guide.map((line) => <li key={line}>{line}</li>)}
          </ul>
        </div>
      </div>
      {notice && <p className="text-xs text-warn">{notice}</p>}
      {left > 0 && <div inert={uploadingBatch || saving}><LinkPhotos productId={productId} hasLink={!!hasLink} onImported={onChange} max={left} /></div>}
      <ErrorText error={error} />
    </div>
  );
}
