"use client";

import { isPhotoOnly } from "@/domain/ad-create/composition";
import { usePreview } from "@/application/content/use-preview";
import { useState } from "react";
import { useConfirm } from "@/ui/shared/confirm";
import { Button, Card, Chip, cx, ErrorText } from "@/ui/shared";
import { ORIGIN } from "@/domain/shared/labels";
import { PhotoSummary, CopyNotices, ReviewSummary } from "./preview-details";
import type { ContentView, RequestView } from "@/application/shared/types";
import { CardCarousel } from "./card-carousel";
import { CopyEditor } from "./copy-editor";
import { PhotoPicker } from "./photo-picker";
import { PublishPanel } from "./publish-panel";
import { ShareImages } from "./share-images";
import { VersionHistory } from "./version-history";

/**
 * 결과 화면. 왼쪽은 인스타그램에 올라갔을 때 모습 그대로(계정·카드·캡션),
 * 오른쪽은 할 일: (필요하면) 일반 지식 확인 → 인스타에 올리기 → 문장 고치기·사진 바꾸기 → 다운로드·다시 만들기. 세부 내역·버전 기록은 접어둔다.
 */
export function Preview({ request, onChanged }: { request: RequestView; onChanged: () => void }) {
  const ask = useConfirm();
  const { repositories, content, account, busy, error, editing, setEditing, photoCard, setPhotoCard, notice, setNotice, viewing, setViewing, old, shown, needsConfirm, act, restore } = usePreview(request, onChanged);

  const noticeBox = notice && (
    <Notice
      text={notice.text}
      busy={busy === "restore"}
      onUndo={notice.undo ? () => void restore(notice.undo!, "방금 고친 것을 되돌렸어요") : undefined}
    />
  );

  return (
    <div className="grid items-start gap-6 lg:grid-cols-[minmax(0,440px)_1fr]">
      {/* 문장을 고치거나 이전 버전을 보는 동안에도 카드를 옆에서 볼 수 있게 붙여둔다 */}
      <div className={cx((editing || viewing != null) && "lg:sticky lg:top-20", "space-y-2")}>
        {viewing != null && (
          <p className="rounded-xl bg-warn/10 px-3.5 py-2 text-sm font-semibold text-warn">
            v{viewing} 보는 중 · 지금 버전은 v{content.version}
          </p>
        )}
        <PostFrame
          username={account.data?.username ?? request.productName ?? "내 계정"}
          picture={account.data?.profilePictureUrl}
          promotion={account.data?.nature === "PROMOTION"}
          content={shown}
          focus={editing === "photo" ? photoCard : null}
        />
      </div>

      {editing === "copy" ? (
        // 버전이 바뀌면(AI 다시 쓰기) 고치던 칸을 새 문장으로 다시 채운다
        <div className="space-y-3">
          {noticeBox}
          <CopyEditor
            key={content.id}
            content={content}
            onClose={() => setEditing(null)}
            onSaved={(message, keepOpen) => {
              setNotice({ text: message, undo: content.id });
              setEditing(keepOpen ? "copy" : null);
              onChanged();
            }}
          />
        </div>
      ) : editing === "photo" ? (
        // 사진을 바꿔도 열어 둔다 (다른 카드도 이어서 바꿀 수 있게)
        <div className="space-y-3">
          {noticeBox}
          <PhotoPicker
            content={content}
            card={photoCard}
            onCard={setPhotoCard}
            onClose={() => setEditing(null)}
            onSaved={(message) => {
              setNotice({ text: message, undo: content.id });
              onChanged();
            }}
          />
        </div>
      ) : viewing != null ? (
        <div className="space-y-4 lg:sticky lg:top-20">
          <Card>
            <h2 className="font-bold">v{viewing} 보는 중</h2>
            <p className="mt-0.5 mb-4 text-sm text-muted">
              {old.loading ? "불러오는 중…" : `${ORIGIN[shown.origin ?? ""] ?? ""}${shown.note ? ` · ${shown.note}` : ""}`}
            </p>
            <div className="grid gap-2 sm:grid-cols-2">
              <Button
                busy={busy === "restore"}
                disabled={shown.version !== viewing}
                onClick={() => void restore(shown.id!, `v${viewing}으로 되돌렸어요`)}
              >
                이 버전으로 되돌리기
              </Button>
              <Button variant="secondary" onClick={() => setViewing(null)}>
                지금 버전 보기
              </Button>
            </div>
            <p className="mt-3 text-xs text-muted">되돌려도 지금 버전은 지워지지 않아요. 이 버전을 복사해 새 버전(v{(content.version ?? 0) + 1})으로 만들어요.</p>
          </Card>
          <ErrorText error={error ?? old.error} />
          <div className="rounded-2xl border border-line bg-surface p-3">
            <p className="mb-2 px-1 text-sm font-bold">버전 기록</p>
            <VersionHistory requestId={request.id!} latest={content.version!} viewing={viewing} onView={setViewing} />
          </div>
        </div>
      ) : (
      <div className="space-y-4 lg:sticky lg:top-20">
        {noticeBox}
        {needsConfirm && (
          <Card className="border-warn/40 bg-warn/5">
            <h2 className="mb-1 font-bold">먼저 확인해주세요</h2>
            <p className="mb-3 text-sm text-muted">브랜드 사실이 아닌 일반 지식 문장이에요. 맞는 내용이어야 게시할 수 있어요.</p>
            <ul className="mb-4 space-y-2 text-[15px]">
              {content.generalKnowledge!.map((k) => (
                <li key={`${k.card}-${k.slot}`} className="flex gap-2">
                  <Chip>{k.card}번</Chip>
                  <span>{k.text}</span>
                </li>
              ))}
            </ul>
            <Button
              busy={busy === "confirm"}
              onClick={() =>
                act("confirm", () => repositories.content.confirmKnowledge({ id: content.id! }))
              }
            >
              모두 맞는 내용이에요
            </Button>
          </Card>
        )}

        <PublishPanel brandId={request.brandId!} content={content} />

        <div className="grid grid-cols-2 gap-2">
          <Button
            variant="secondary"
            onClick={() => {
              setNotice(null);
              setEditing("copy");
            }}
          >
            문장 고치기
          </Button>
          <Button
            variant="secondary"
            disabled={(content.photos?.used ?? 0) === 0}
            title={(content.photos?.used ?? 0) === 0 ? "사진이 들어간 카드가 없어요" : undefined}
            onClick={() => {
              setNotice(null);
              setEditing("photo");
            }}
          >
            사진 바꾸기
          </Button>
        </div>

        {(content.coverOptions?.length ?? 0) > 0 && (
          <button type="button" className="text-sm text-muted hover:text-ink" onClick={() => { setNotice(null); setEditing("copy"); }}>
            표지 문구 다른 안 {content.coverOptions!.length}개
          </button>
        )}

        <ShareImages content={content} />

        <Button
          variant="secondary"
          className="w-full py-3"
          busy={busy === "download"}
          onClick={() => act("download", () => repositories.content.download(content.id!, zipName(request.productName, content.version)))}
        >
          <span className="flex flex-col items-center">
            <span className="font-semibold">↓ 결과물 내려받기</span>
            <span className="text-xs font-normal text-muted">카드 이미지 {content.cards?.length ?? 0}장 + 캡션 · 압축 파일(ZIP)</span>
          </span>
        </Button>
        <div className="grid grid-cols-1 gap-2">
          <Button
            variant="secondary"
            busy={busy === "regen"}
            onClick={async () => {
              const ok = await ask({
                title: "처음부터 다시 만들까요?",
                message: "같은 내용으로 새로 만들어요. 지금 결과는 이전 버전으로 남아요.",
                confirmLabel: "다시 만들기",
              });
              if (!ok) return;
              void act("regen", () => repositories.request.regenerate({ id: request.id! }));
            }}
          >
            다시 만들기
          </Button>
        </div>
        <ErrorText error={error} />

        <CopyNotices content={content} />
        <PhotoSummary content={content} omitted={request.brief?.mixedLayout?.omitted?.map(o => o.reason ?? "").filter(Boolean)} byOrder={!!request.brief?.template && isPhotoOnly(request.brief.template)} />
        <ReviewSummary content={content} />
        {content.version! > 1 && (
          <details className="group rounded-2xl border border-line bg-surface p-4">
            <summary className="flex cursor-pointer list-none items-center gap-2">
              <span className="font-bold">버전 기록</span>
              <Chip>v{content.version}</Chip>
              <span className="ml-auto text-sm text-muted group-open:hidden">이전 버전 보기·되돌리기</span>
            </summary>
            <div className="mt-3">
              <VersionHistory requestId={request.id!} latest={content.version!} viewing={null} onView={setViewing} />
            </div>
          </details>
        )}
      </div>
      )}
    </div>
  );
}

function Notice({ text, busy, onUndo }: { text: string; busy: boolean; onUndo?: () => void }) {
  return (
    <div className="flex items-center gap-2 rounded-xl bg-ok/10 px-3.5 py-2.5 text-sm font-semibold text-ok">
      <span className="flex-1">{text}</span>
      {onUndo && (
        <button type="button" onClick={onUndo} disabled={busy} className="shrink-0 rounded-lg px-2 py-1 text-ink hover:bg-ok/10 disabled:opacity-50">
          {busy ? "되돌리는 중…" : "되돌리기"} <kbd className="ml-1 text-xs font-normal text-muted">⌘Z</kbd>
        </button>
      )}
    </div>
  );
}

/** 인스타그램 피드에 올라갔을 때 모습: 계정 줄 → 카드 넘기기 → 캡션(접힘) → 해시태그 */
function PostFrame({
  username,
  picture,
  promotion,
  content,
  focus,
}: {
  username: string;
  picture?: string;
  promotion: boolean;
  content: ContentView;
  /** 이 번호의 카드로 넘겨 보여 준다 (사진 바꾸기에서 고른 카드) */
  focus?: number | null;
}) {
  const [open, setOpen] = useState(false);
  const caption = content.caption ?? "";
  const [first, ...rest] = caption.split("\n");
  return (
    <article className="overflow-hidden rounded-2xl border border-line bg-surface">
      <header className="flex items-center gap-2.5 px-3 py-2.5">
        {picture ? (
          // eslint-disable-next-line @next/next/no-img-element -- 인스타 프로필 사진
          <img src={picture} alt="" className="h-8 w-8 rounded-full object-cover" />
        ) : (
          <span className="flex h-8 w-8 items-center justify-center rounded-full bg-ink text-xs font-bold text-white">
            {username.slice(0, 1)}
          </span>
        )}
        <div className="leading-tight">
          <p className="text-sm font-semibold">{username}</p>
          {promotion && <p className="text-xs text-muted">광고</p>}
        </div>
        <span className="ml-auto text-xs text-muted">v{content.version}</span>
      </header>
      <CardCarousel cards={content.cards ?? []} bare focus={focus} />
      <div className="space-y-1.5 px-3 pt-3 pb-4 text-[14px] leading-relaxed">
        <p className="whitespace-pre-wrap">
          <span className="mr-1.5 font-semibold">{username}</span>
          {open || rest.length === 0 ? caption : first}
          {!open && rest.length > 0 && (
            <button type="button" onClick={() => setOpen(true)} className="ml-1 text-muted">
              ... 더 보기
            </button>
          )}
        </p>
        <p className="text-accent">{content.hashtags?.join(" ")}</p>
      </div>
    </article>
  );
}

/** AI가 사진을 보고 골랐는지, 뺀 사진과 이유. 사진만은 일부러 순서대로 넣으므로 "AI가 확인 못 함" 안내를 빼고, 혼합형에서 빠진 카드와 이유를 함께 보여 준다 */
/** 내려받는 파일 이름: "제품명_v1.zip". 파일 이름에 못 쓰는 글자는 뺀다 */
function zipName(productName: string | undefined, version: number | undefined): string {
  const name = (productName ?? "").replace(/[\\/:*?"<>|]+/g, " ").replace(/\s+/g, " ").trim().slice(0, 60) || "briefly";
  return `${name}_v${version ?? 1}.zip`;
}
