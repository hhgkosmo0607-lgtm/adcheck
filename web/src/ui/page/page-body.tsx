"use client";

import { useState } from "react";
import { blockKey, blockLook, blockSeverity, factOf, sectionLabel, showsImages, specRow } from "@/domain/page/page";
import type { PageBlock, PageView } from "@/domain/page/types";
import { Button, Card, cx, Textarea } from "@/ui/shared";
import { useConfirm } from "@/ui/shared/confirm";

export interface BlockActions {
  /** 처리 중인 블록의 이름표 */
  busy: string | null;
  edit(sectionIndex: number, blockIndex: number, draft: string): Promise<boolean>;
  remove(sectionIndex: number, blockIndex: number): Promise<boolean>;
}

/** 제목과 구역·블록. 블로그는 글처럼, 상세페이지는 이미지 미리보기 아래에 구역별 글. */
export function PageBody({ page, highlight, actions }: { page: PageView; highlight: string | null; actions: BlockActions }) {
  const detail = showsImages(page.kind);
  const images = page.images ?? [];
  return (
    <div className="space-y-5">
      {detail && images.length > 0 && (
        <Card>
          <h2 className="mb-1 text-lg font-bold">이미지 미리보기</h2>
          <p className="mb-4 text-sm text-muted">쇼핑몰에 올라가는 모습이에요. 아래 글을 고치면 이미지도 다시 그려요.</p>
          <div className="mx-auto max-h-[70vh] max-w-md overflow-y-auto rounded-xl border border-line">
            {images.map((url, i) => (
              // eslint-disable-next-line @next/next/no-img-element -- 저장소 주소라 이미지 최적화를 거치지 않는다
              <img key={url} src={url} alt={`상세페이지 이미지 ${i + 1}`} className="block w-full" />
            ))}
          </div>
        </Card>
      )}
      <Card>
        <article className={cx("mx-auto", !detail && "max-w-2xl")}>
          <h2 className="text-2xl font-bold leading-snug tracking-tight">{page.title || "제목 없음"}</h2>
          <p className="mt-1 text-sm text-muted">문장을 누르면 고치거나 지울 수 있어요. 번호를 누르면 근거를 볼 수 있어요.</p>
          {(page.sections ?? []).map((section, s) => (
            <section key={s} id={blockKey(s, null)}
              className={cx("mt-7 scroll-mt-24 rounded-xl", highlight === blockKey(s, null) && "outline outline-2 outline-offset-8 outline-accent")}>
              {detail && <p className="mb-1 text-xs font-semibold text-muted">{sectionLabel(section.kind)}</p>}
              {section.heading && <h3 className="mb-3 text-lg font-bold">{section.heading}</h3>}
              {section.photoUrl && (
                // eslint-disable-next-line @next/next/no-img-element -- 저장소 주소라 이미지 최적화를 거치지 않는다
                <img src={section.photoUrl} alt="" className="mb-3 max-h-80 w-full rounded-xl object-cover" />
              )}
              <div className="space-y-2">
                {(section.blocks ?? []).map((block, b) => (
                  <BlockItem key={`${b}-${block.text}`} page={page} block={block} sectionIndex={s} blockIndex={b}
                    highlighted={highlight === blockKey(s, b)} actions={actions} />
                ))}
                {(section.blocks ?? []).length === 0 && <p className="text-sm text-muted">이 구역에는 글이 없어요.</p>}
              </div>
            </section>
          ))}
        </article>
      </Card>
    </div>
  );
}

function BlockText({ block }: { block: PageBlock }) {
  const look = blockLook(block.type);
  if (look === "bullet") return <span className="flex gap-2"><span aria-hidden>•</span><span>{block.text}</span></span>;
  if (look === "spec") {
    const { name, value } = specRow(block.text);
    return <span className="flex gap-3"><span className="w-24 shrink-0 font-semibold">{name}</span><span>{value}</span></span>;
  }
  if (look === "notice") return <span className="block rounded-lg bg-line/40 px-3 py-2 text-sm text-muted">{block.text}</span>;
  return <span className="block">{block.text}</span>;
}

function BlockItem({ page, block, sectionIndex, blockIndex, highlighted, actions }: {
  page: PageView; block: PageBlock; sectionIndex: number; blockIndex: number; highlighted: boolean; actions: BlockActions;
}) {
  const confirm = useConfirm();
  const [draft, setDraft] = useState<string | null>(null);
  const [openFact, setOpenFact] = useState<string | null>(null);
  const key = blockKey(sectionIndex, blockIndex);
  const busy = actions.busy === key;
  const severity = blockSeverity(page, sectionIndex, blockIndex);
  const fact = openFact ? factOf(page.facts, openFact) : null;

  async function save() {
    if (draft !== null && await actions.edit(sectionIndex, blockIndex, draft)) setDraft(null);
  }
  async function remove() {
    if (!await confirm({ title: "이 문장을 지울까요?", message: "지운 뒤에는 검수를 다시 해요.", danger: true, confirmLabel: "지우기" })) return;
    if (await actions.remove(sectionIndex, blockIndex)) setDraft(null);
  }

  return (
    <div id={key} className={cx(
      "scroll-mt-24 rounded-lg border-l-2 px-2 py-1 transition",
      severity === "bad" ? "border-bad" : severity === "warn" ? "border-warn" : "border-transparent",
      highlighted && "bg-accent/10",
    )}>
      {draft === null ? (
        <div className="flex items-start gap-2">
          <button type="button" className="min-w-0 flex-1 whitespace-pre-line text-left text-[15px] leading-7 hover:bg-background"
            aria-label="문장 고치기" onClick={() => setDraft(block.text)}>
            <BlockText block={block} />
          </button>
          {(block.factIds ?? []).length > 0 && (
            <span className="flex shrink-0 flex-wrap gap-1 pt-1">
              {(block.factIds ?? []).map(code => (
                <button key={code} type="button" aria-expanded={openFact === code} aria-label={`근거 ${code} 보기`}
                  className={cx("rounded-full px-2 py-0.5 text-[11px] font-semibold", openFact === code ? "bg-accent text-accent-ink" : "bg-line/70 text-muted hover:text-ink")}
                  onClick={() => setOpenFact(openFact === code ? null : code)}>
                  {code}
                </button>
              ))}
            </span>
          )}
        </div>
      ) : (
        <div className="space-y-2">
          <Textarea value={draft} onChange={e => setDraft(e.target.value)} className="min-h-20" aria-label="고칠 문장" autoFocus />
          <div className="flex flex-wrap gap-2">
            <Button className="px-3 py-1.5 text-sm" busy={busy} disabled={!draft.trim()} onClick={() => void save()}>저장</Button>
            <Button variant="secondary" className="px-3 py-1.5 text-sm" disabled={busy} onClick={() => setDraft(null)}>취소</Button>
            <Button variant="danger" className="ml-auto px-3 py-1.5 text-sm" disabled={busy} onClick={() => void remove()}>지우기</Button>
          </div>
        </div>
      )}
      {openFact && (
        <div className="mt-2 rounded-lg border border-line bg-background px-3 py-2 text-sm">
          {fact ? <>
            <p><span className="font-semibold">사실 {fact.code}</span> {fact.content}</p>
            {fact.evidence && <p className="mt-1 text-muted">근거: {fact.evidence}</p>}
          </> : <p className="text-bad">사실 목록에 없는 번호예요 ({openFact}).</p>}
        </div>
      )}
    </div>
  );
}
