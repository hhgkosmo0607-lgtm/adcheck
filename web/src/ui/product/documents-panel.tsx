"use client";

import { useRef, useState } from "react";
import type { Documents } from "@/application/product/use-documents";
import { DOC_ACCEPT, DOC_HINT, docDeleteMessage, docDetail, docStatus, isDocWorking } from "@/domain/product/documents";
import type { StoreDocument } from "@/domain/product/store-types";
import { Button, Chip, cx, ErrorText, Spinner } from "@/ui/shared";
import { useConfirm } from "@/ui/shared/confirm";

/** 제품 화면과 저장소(한꺼번에 넣기)가 다른 글을 쓰는 곳 */
export interface DocumentsTexts {
  drop: string;
  empty: string;
  detail(doc: StoreDocument): string;
  deleteMessage(doc: StoreDocument): string;
}

const PRODUCT_TEXTS: DocumentsTexts = {
  drop: "문서를 여기에 끌어다 놓으세요",
  empty: "아직 올린 문서가 없어요. 제품 소개서, 시험 성적서, 상세페이지 원고, 라벨·포장 사진처럼 사실이 적힌 자료를 올려 주세요. 사진과 스캔한 쪽은 AI가 글자를 읽어요.",
  detail: docDetail,
  deleteMessage: docDeleteMessage,
};

/**
 * 자료: 문서를 올리면 서버가 읽어 사실을 뽑는다 (확정 대기로 들어온다).
 * 문서 목록과 다시 읽기는 부르는 화면이 들고 있다 (탭을 옮겨도 읽기가 이어지게).
 * 끌어다 놓기 또는 파일 고르기 → 진행 상태(완료까지 주기적으로 다시 읽기) → 뽑은 사실 수·못 읽은 쪽 수.
 */
export function DocumentsPanel({ docs, texts = PRODUCT_TEXTS }: { docs: Documents; texts?: DocumentsTexts }) {
  const ask = useConfirm();
  const input = useRef<HTMLInputElement>(null);
  const [over, setOver] = useState(false);
  const [removing, setRemoving] = useState<string | null>(null);
  const [removeError, setRemoveError] = useState<unknown>(null);
  const busy = docs.uploading.length > 0;

  function pick(files: FileList | null) {
    if (files && files.length > 0) void docs.upload([...files]);
    if (input.current) input.current.value = "";
  }

  async function remove(doc: StoreDocument) {
    if (!await ask({ title: "문서를 지울까요?", message: texts.deleteMessage(doc), confirmLabel: "지우기", danger: true })) return;
    setRemoving(doc.id);
    setRemoveError(null);
    try {
      await docs.remove(doc.id);
    } catch (e) {
      setRemoveError(e);
    } finally {
      setRemoving(null);
    }
  }

  return (
    <div className="space-y-4">
      <div
        onDragOver={(e) => { e.preventDefault(); setOver(true); }}
        onDragLeave={() => setOver(false)}
        onDrop={(e) => { e.preventDefault(); setOver(false); pick(e.dataTransfer.files); }}
        className={cx("rounded-xl border-2 border-dashed px-4 py-8 text-center transition-colors", over ? "border-accent bg-tint" : "border-line")}
      >
        <p className="text-[15px] font-semibold">{texts.drop}</p>
        <p className="mt-1 text-sm text-muted">{DOC_HINT}</p>
        <input ref={input} type="file" multiple accept={DOC_ACCEPT} className="sr-only" tabIndex={-1} aria-hidden="true" onChange={(e) => pick(e.target.files)} />
        <Button variant="secondary" className="mt-4" busy={busy} onClick={() => input.current?.click()}>
          {busy ? `올리는 중 (${docs.uploading.length}개 남음)` : "파일 고르기"}
        </Button>
      </div>
      {docs.problems.map((problem, i) => <ErrorText key={i} error={problem} />)}
      {removeError != null && <ErrorText error={removeError} />}

      {docs.loading ? <Spinner small /> : docs.error != null ? <ErrorText error={docs.error} /> : docs.documents.length === 0 ? (
        <p className="text-sm text-muted">{texts.empty}</p>
      ) : (
        <ul className="divide-y divide-line rounded-xl border border-line">
          {docs.documents.map(doc => {
            const status = docStatus(doc);
            return (
              <li key={doc.id} className="flex flex-wrap items-center gap-x-3 gap-y-2 p-3 sm:p-4">
                <div className="min-w-0 flex-1 basis-56">
                  <p className="flex flex-wrap items-center gap-2">
                    <span className="min-w-0 truncate text-[15px] font-semibold">{doc.name}</span>
                    <Chip tone={status.tone}>{status.label}</Chip>
                  </p>
                  <p className={cx("mt-0.5 flex items-center gap-2 text-sm", status.tone === "bad" ? "text-bad" : "text-muted")} aria-live="polite">
                    {isDocWorking(doc) && <Spinner small />}
                    {texts.detail(doc)}
                  </p>
                </div>
                <Button size="sm" variant="ghost" busy={removing === doc.id} disabled={removing !== null} aria-label={`${doc.name} 지우기`} onClick={() => void remove(doc)}>지우기</Button>
              </li>
            );
          })}
        </ul>
      )}
    </div>
  );
}
