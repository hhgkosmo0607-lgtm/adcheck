"use client";

import { useState } from "react";
import { showsImages } from "@/domain/page/page";
import { blockKey, blockLook, canChangePhotos, canRemoveSection, evidenceLabel, factOf, hasNotice, sectionLabel, specRow } from "@/domain/page/sections";
import { blockFindings, blockSeverity, ruleLabel, severityLabel } from "@/domain/page/review";
import type { PageBlock, PageSection, PageView } from "@/domain/page/types";
import { Button, Card, Chip, cx, Textarea } from "@/ui/shared";
import { useConfirm } from "@/ui/shared/confirm";

export interface BlockActions {
  /** 처리 중인 블록의 이름표 */
  busy: string | null;
  edit(sectionIndex: number, blockIndex: number, draft: string): Promise<boolean>;
  remove(sectionIndex: number, blockIndex: number): Promise<boolean>;
}

export interface SectionActions {
  /** 처리 중인 블록·구역의 이름표 */
  busy: string | null;
  moveSection(sectionIndex: number, step: -1 | 1): Promise<boolean>;
  removeSection(sectionIndex: number): Promise<boolean>;
  /** photoId가 null이면 사진을 뺀다 */
  changePhoto(sectionIndex: number, photoId: string | null): Promise<boolean>;
}

/** 제목과 구역·블록. 블로그는 글처럼, 상세페이지는 이미지 미리보기 아래에 구역별 글. */
export function PageBody({ page, highlight, actions }: { page: PageView; highlight: string | null; actions: BlockActions & SectionActions }) {
  const detail = showsImages(page.kind);
  const images = page.images ?? [];
  return (
    <div className="space-y-5">
      {detail && images.length > 0 && (
        <Card>
          <h2 className="mb-1 text-lg font-bold">이미지 미리보기</h2>
          <p className="mb-4 text-sm text-muted">쇼핑몰에 올라가는 모습이에요. 아래 글을 고치면 이미지도 다시 그려요.</p>
          <div className="max-h-[70vh] max-w-md overflow-y-auto rounded-xl border border-line">
            {images.map((url, i) => (
              // eslint-disable-next-line @next/next/no-img-element -- 저장소 주소라 이미지 최적화를 거치지 않는다
              <img key={url} src={url} alt={`상세페이지 이미지 ${i + 1}`} className="block w-full" />
            ))}
          </div>
        </Card>
      )}
      <Card>
        <article className="max-w-2xl">
          <p className="mb-4 rounded-lg bg-wash px-3 py-2 text-sm text-muted">문장을 누르면 고치거나 지울 수 있어요. ‘근거 1’ 같은 표시를 누르면 어떤 자료로 쓴 문장인지 볼 수 있어요. 구역 오른쪽 위 단추로 순서를 바꾸거나 구역을 지울 수 있어요.</p>
          <h2 className="text-2xl font-bold leading-snug tracking-tight">{page.title || "제목 없음"}</h2>
          {(page.sections ?? []).map((section, s) => (
            <section key={s} id={blockKey(s, null)}
              className={cx("mt-7 scroll-mt-24 rounded-xl", highlight === blockKey(s, null) && "outline-2 outline-offset-8 outline-accent")}>
              <SectionTools page={page} section={section} index={s} actions={actions} label={detail ? sectionLabel(section) : null} />
              {section.heading && <h3 className="mb-3 text-lg font-bold">{section.heading}</h3>}
              {section.photoUrl && (
                // eslint-disable-next-line @next/next/no-img-element -- 저장소 주소라 이미지 최적화를 거치지 않는다
                <img src={section.photoUrl} alt="" className="mb-3 max-h-80 w-full rounded-xl object-cover" />
              )}
              {canChangePhotos(page) && <PhotoPicker page={page} section={section} index={s} actions={actions} />}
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

/** 구역 이름과 순서 바꾸기·지우기 단추 */
function SectionTools({ page, section, index, actions, label }: {
  page: PageView; section: PageSection; index: number; actions: SectionActions; label: string | null;
}) {
  const confirm = useConfirm();
  const count = page.sections?.length ?? 0;
  const working = actions.busy !== null;
  const name = section.heading || label || `${index + 1}번째 구역`;

  async function remove() {
    if (!await confirm({ title: "이 구역을 지울까요?", message: "구역 안의 글이 모두 빠지고, 검수를 다시 해요.", danger: true, confirmLabel: "구역 지우기" })) return;
    await actions.removeSection(index);
  }

  return (
    <div className="mb-1 flex flex-wrap items-center gap-2">
      {label && <p className="text-xs font-semibold text-muted">{label}</p>}
      <div className="ml-auto flex flex-wrap gap-1.5">
        <Button variant="secondary" size="sm" disabled={working || index === 0}
          aria-label={`${name} 위로 옮기기`} onClick={() => void actions.moveSection(index, -1)}>위로</Button>
        <Button variant="secondary" size="sm" disabled={working || index === count - 1}
          aria-label={`${name} 아래로 옮기기`} onClick={() => void actions.moveSection(index, 1)}>아래로</Button>
        {canRemoveSection(page, index) ? (
          <Button variant="danger" size="sm" disabled={working} busy={actions.busy === blockKey(index, null)}
            aria-label={`${name} 지우기`} onClick={() => void remove()}>구역 지우기</Button>
        ) : hasNotice(section) ? (
          <span className="self-center text-xs text-muted">필수 고지가 있어 지울 수 없어요</span>
        ) : null}
      </div>
    </div>
  );
}

/** 상세페이지 구역의 사진 고르기: 제품 사진 중 하나 또는 사진 없이 */
function PhotoPicker({ page, section, index, actions }: { page: PageView; section: PageSection; index: number; actions: SectionActions }) {
  const [open, setOpen] = useState(false);
  const working = actions.busy !== null;
  const current = section.photoId ?? null;

  async function choose(photoId: string | null) {
    if (await actions.changePhoto(index, photoId)) setOpen(false);
  }

  if (!open) {
    return (
      <div className="mb-3">
        <Button variant="secondary" size="sm" disabled={working} onClick={() => setOpen(true)}>
          {current ? "사진 바꾸기" : "사진 넣기"}
        </Button>
      </div>
    );
  }
  return (
    <div className="mb-3 rounded-xl border border-line p-3">
      <p className="mb-2 text-sm font-semibold">이 구역에 넣을 사진을 고르세요</p>
      <div className="flex flex-wrap gap-2">
        {(page.photos ?? []).map((photo, i) => (
          <button key={photo.id} type="button" disabled={working} aria-pressed={current === photo.id} aria-label={`제품 사진 ${i + 1}`}
            className={cx("size-20 overflow-hidden rounded-lg border-2 disabled:opacity-60", current === photo.id ? "border-accent" : "border-transparent hover:border-line")}
            onClick={() => void choose(photo.id)}>
            {/* eslint-disable-next-line @next/next/no-img-element -- 저장소 주소라 이미지 최적화를 거치지 않는다 */}
            <img src={photo.url} alt="" className="size-full object-cover" />
          </button>
        ))}
      </div>
      <div className="mt-3 flex flex-wrap gap-2">
        {current && <Button variant="secondary" size="sm" disabled={working} busy={actions.busy === blockKey(index, null)}
          onClick={() => void choose(null)}>사진 빼기</Button>}
        <Button variant="secondary" size="sm" disabled={working} onClick={() => setOpen(false)}>닫기</Button>
      </div>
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
  if (look === "notice") return <span className="block rounded-lg bg-wash px-3 py-2 text-sm text-muted">{block.text}</span>;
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
  const findings = blockFindings(page, sectionIndex, blockIndex);
  const fixed = blockLook(block.type) === "notice";

  async function save() {
    if (draft !== null && await actions.edit(sectionIndex, blockIndex, draft)) setDraft(null);
  }
  async function remove() {
    if (!await confirm({ title: "이 문장을 지울까요?", message: "지운 뒤에는 검수를 다시 해요.", danger: true, confirmLabel: "지우기" })) return;
    if (await actions.remove(sectionIndex, blockIndex)) setDraft(null);
  }

  return (
    <div id={key} className={cx(
      "scroll-mt-24 border-l-2 py-1 pr-1 pl-3 transition-colors",
      severity === "bad" ? "border-bad" : severity === "warn" ? "border-warn" : "border-transparent",
      highlighted && "bg-tint",
    )}>
      {fixed ? (
        // 필수 고지는 지우거나 고치면 내보내기가 막히고 되살릴 길이 없다: 브랜드 설정에서만 바꾼다
        <div>
          <BlockText block={block} />
          <p className="mt-1 text-xs text-muted">필수 고지는 여기서 고치지 않아요. 문구를 바꾸려면 브랜드 설정에서 고친 뒤 다시 만들어 주세요.</p>
        </div>
      ) : draft === null ? (
        <div className="flex items-start gap-2">
          <button type="button" className="-mx-1.5 min-w-0 flex-1 whitespace-pre-line rounded-lg px-1.5 py-1 text-left text-[16px] leading-7 hover:bg-wash"
            title="눌러서 고치기" onClick={() => setDraft(block.text)}>
            <BlockText block={block} />
          </button>
          {(block.factIds ?? []).length > 0 && (
            <span className="flex shrink-0 flex-wrap justify-end gap-1 pt-1">
              {(block.factIds ?? []).map(code => (
                // 화면에는 "근거 1"로 보이고, 서버 번호(code)는 그대로 둔다
                <button key={code} type="button" aria-expanded={openFact === code} aria-label={`${evidenceLabel(code, page.facts)} 보기`}
                  className={cx("min-h-7 whitespace-nowrap rounded-full border px-2.5 text-xs font-semibold", openFact === code ? "border-accent bg-tint text-accent-strong" : "border-line text-muted hover:border-accent hover:text-accent-strong")}
                  onClick={() => setOpenFact(openFact === code ? null : code)}>
                  {evidenceLabel(code, page.facts)}
                </button>
              ))}
            </span>
          )}
        </div>
      ) : (
        <div className="space-y-2">
          <Textarea value={draft} onChange={e => setDraft(e.target.value)} className="min-h-20" aria-label="고칠 문장" autoFocus />
          <div className="flex flex-wrap gap-2">
            <Button size="sm" busy={busy} disabled={!draft.trim()} onClick={() => void save()}>저장하고 다시 검수</Button>
            <Button variant="secondary" size="sm" disabled={busy} onClick={() => setDraft(null)}>취소</Button>
            <Button variant="danger" size="sm" className="ml-auto" disabled={busy} onClick={() => void remove()}>문장 지우기</Button>
          </div>
        </div>
      )}
      {findings.length > 0 && draft === null && (
        <ul className="mt-1 space-y-1">
          {findings.map((finding, i) => {
            const level = severityLabel(finding);
            return (
              <li key={i} className="flex flex-wrap items-center gap-x-2 gap-y-0.5 text-sm">
                <Chip tone={level.tone}>{level.label}</Chip>
                <span className="text-muted">{finding.message || ruleLabel(finding.rule)}</span>
              </li>
            );
          })}
        </ul>
      )}
      {openFact && (
        <div className="mt-2 rounded-lg border border-line bg-wash px-3 py-2.5 text-sm" role="note">
          {fact ? <>
            <p className="font-semibold">{evidenceLabel(openFact, page.facts)}</p>
            <p className="mt-1"><span className="text-muted">사실</span> {fact.content}</p>
            {fact.evidence && <p className="mt-0.5"><span className="text-muted">근거</span> {fact.evidence}</p>}
          </> : <p className="text-bad">제품의 사실 목록에 없는 번호예요.</p>}
        </div>
      )}
    </div>
  );
}
