"use client";

import { useCopyEditor, CAPTION_MAX, HASHTAG_MAX, len, key, type Rejection } from "@/application/content/use-copy-editor";
import { useEffect, useRef, useState } from "react";
import { Button, Chip, cx, ErrorText, Input, Textarea } from "@/ui/shared";
import { CARD_ROLE } from "@/domain/shared/labels";
import type { CardView, ContentView } from "@/application/shared/types";

const SLOT_LABEL: Record<string, string> = { title: "제목", subtitle: "부제", body: "본문", cta: "행동 문구" };
const HOOK_LABEL: Record<string, string> = { QUESTION: "질문형", NUMBER: "숫자형", PAIN: "고민 공감형", SCENE: "장면형", PROMISE: "결과형", IDENTITY: "정체성형", PROOF: "증거형" };
const QUICK = ["더 짧게", "더 친근하게", "더 강렬하게", "다르게 다시 써줘"];
/**
 * 문장 고치기. 두 가지 방법:
 * 1) 직접 고치기 — 칸마다 글자 수를 보면서 고치고, 저장하면 새 버전으로 카드를 다시 그린다.
 * 2) AI로 다시 쓰기 — 카드 하나만 "더 짧게"처럼 요청해서 다시 쓴다. 바로 새 버전이 된다.
 * 규칙 위반(글자 수·금지 표현)은 저장되지 않고, AI 검수 지적은 확인하면 저장된다. 이전 버전은 그대로 남는다.
 */
export function CopyEditor({
  content,
  onSaved,
  onClose,
}: {
  content: ContentView;
  onSaved: (message: string, keepOpen: boolean) => void;
  onClose: () => void;
}) {
  const { cards, drafts, setDrafts, caption, setCaption, tags, setTags, setCoverOption, busy, error, rejected, setRejected, original, value, tagList, changedSlots, captionChanged, tagsChanged, dirty, overLimit, flagged, save, rewrite } = useCopyEditor(content, onSaved);

  return (
    <div className="space-y-4">
      <div className="flex items-center justify-between">
        <div>
          <h2 className="text-lg font-bold">문장 고치기</h2>
          <p className="text-sm text-muted">저장하면 새 버전이 만들어져요. 지금 버전(v{content.version})은 그대로 남아요.</p>
        </div>
        <Button variant="secondary" onClick={onClose} disabled={!!busy}>
          닫기
        </Button>
      </div>

      {(content.coverOptions?.length ?? 0) > 0 && (
        <section className="space-y-3 rounded-2xl border border-line bg-surface p-4">
          <h3 className="font-semibold">표지 다른 안</h3>
          {content.coverOptions!.map((option, i) => (
            <div key={i} className="rounded-xl border border-line p-3">
              <Chip>{option.hook ? HOOK_LABEL[option.hook] ?? option.hook : "원래 표지"}</Chip>
              <p className="mt-2 whitespace-pre-wrap font-semibold">{option.title}</p>
              {option.subtitle && <p className="mt-1 whitespace-pre-wrap text-sm text-muted">{option.subtitle}</p>}
              <Button
                variant="secondary"
                className="mt-2"
                disabled={!!busy}
                onClick={() => {
                  setDrafts((d) => ({ ...d, [key(1, "title")]: option.title ?? "", [key(1, "subtitle")]: option.subtitle ?? "" }));
                  setCoverOption((option.title ?? "").trim() === original(1, "title").trim() &&
                    (option.subtitle ?? "").trim() === original(1, "subtitle").trim() ? undefined : i);
                  setRejected(null);
                }}
              >
                이 안으로
              </Button>
            </div>
          ))}
        </section>
      )}

      {cards.map((c) => (
        <CardBlock
          key={c.index}
          card={c}
          value={value}
          flagged={flagged}
          onChange={(slot, v) => {
            const next = { ...drafts, [key(c.index!, slot)]: v };
            setDrafts(next);
            if (c.index === 1 && ["title", "subtitle"].every((name) =>
              (next[key(1, name)] ?? original(1, name)).trim() === original(1, name).trim())) setCoverOption(undefined);
            setRejected(null);
          }}
          aiBusy={busy === `ai-${c.index}`}
          aiDisabled={!!busy || dirty}
          onRewrite={(instruction) => rewrite(c.index!, instruction)}
        />
      ))}

      <section className="rounded-2xl border border-line bg-surface p-4">
        <p className="mb-2 font-semibold">캡션 · 해시태그</p>
        <SlotField
          label="캡션"
          value={caption}
          max={CAPTION_MAX}
          flagged={flagged.has(key(0, "caption"))}
          rows={5}
          onChange={(v) => {
            setCaption(v);
            setRejected(null);
          }}
        />
        <label className="mt-3 block text-sm">
          <span className="mb-1 flex justify-between text-muted">
            해시태그 <span className={cx(tagsChanged && tagList.length > HASHTAG_MAX && "font-semibold text-bad")}>{tagList.length}/{HASHTAG_MAX}개</span>
          </span>
          <Input
            value={tags}
            onChange={(e) => {
              setTags(e.target.value);
              setRejected(null);
            }}
            placeholder="#텀블러 #보온병"
            className={cx(flagged.has(key(0, "hashtags")) && "border-bad")}
          />
        </label>
        {!tagsChanged && tagList.length > HASHTAG_MAX && <p className="mt-1 text-xs text-muted">저장하면 앞의 5개만 남아요</p>}
      </section>

      {rejected && <RejectionBox rejected={rejected} busy={busy === "save"} onAccept={() => save(true)} />}
      <ErrorText error={error} />

      {/* 아래 고정 저장 버튼 */}
      <div className="sticky bottom-0 -mx-1 border-t border-line bg-background/95 px-1 py-3 backdrop-blur">
        <Button
          className="w-full"
          busy={busy === "save"}
          disabled={!dirty || overLimit || (!!busy && busy !== "save") || (rejected?.problems.length ?? 0) > 0}
          onClick={() => save(false)}
        >
          {!dirty ? "고친 문장이 없어요" : overLimit ? "글자 수를 줄여주세요" : `저장하고 새 버전 만들기 (${changedSlots.length + (captionChanged ? 1 : 0) + (tagsChanged ? 1 : 0)}곳)`}
        </Button>
        {dirty && <p className="mt-1.5 text-center text-xs text-muted">AI 다시 쓰기는 저장하거나 닫은 뒤에 쓸 수 있어요</p>}
      </div>
    </div>
  );
}

function CardBlock({
  card,
  value,
  flagged,
  onChange,
  aiBusy,
  aiDisabled,
  onRewrite,
}: {
  card: CardView;
  value: (card: number, slot: string) => string;
  flagged: Set<string>;
  onChange: (slot: string, v: string) => void;
  aiBusy: boolean;
  aiDisabled: boolean;
  onRewrite: (instruction: string) => void;
}) {
  const [ask, setAsk] = useState("");
  return (
    <section className="rounded-2xl border border-line bg-surface p-4">
      <div className="mb-3 flex items-center gap-3">
        {/* eslint-disable-next-line @next/next/no-img-element -- 서명된 주소 */}
        <img src={card.imageUrl} alt="" className="h-16 w-[52px] shrink-0 rounded-md border border-line object-cover" />
        <div>
          <p className="font-semibold">
            {card.index}번 <span className="font-normal text-muted">· {CARD_ROLE[card.role ?? ""] ?? card.role}</span>
          </p>
          {card.slots?.some((s) => s.generalKnowledge) && <Chip tone="warn">일반 지식 문장</Chip>}
        </div>
      </div>

      <div className="space-y-3">
        {(card.slots ?? []).map((s) => (
          <SlotField
            key={s.name}
            label={SLOT_LABEL[s.name!] ?? s.name!}
            value={value(card.index!, s.name!)}
            max={card.limits?.[s.name!]}
            flagged={flagged.has(key(card.index!, s.name!))}
            rows={s.name === "body" ? 3 : 1}
            onChange={(v) => onChange(s.name!, v)}
          />
        ))}
      </div>

      {/* AI로 이 카드만 다시 쓰기 */}
      <div className="mt-3 border-t border-line pt-3">
        <p className="mb-2 text-xs font-semibold text-muted">AI로 이 카드만 다시 쓰기</p>
        <div className="flex flex-wrap gap-1.5">
          {QUICK.map((q) => (
            <button
              key={q}
              type="button"
              disabled={aiDisabled}
              onClick={() => onRewrite(q)}
              className="rounded-full border border-line px-3 py-1 text-sm hover:border-ink disabled:opacity-40"
            >
              {q}
            </button>
          ))}
        </div>
        <form
          className="mt-2 flex gap-2"
          onSubmit={(e) => {
            e.preventDefault();
            if (ask.trim()) onRewrite(ask.trim());
          }}
        >
          <Input
            value={ask}
            maxLength={200}
            onChange={(e) => setAsk(e.target.value)}
            placeholder="직접 요청 (예: 숫자를 제목에 넣어줘)"
            disabled={aiDisabled}
            className="flex-1"
          />
          <Button variant="secondary" type="submit" busy={aiBusy} disabled={aiDisabled || !ask.trim()} className="shrink-0">
            다시 쓰기
          </Button>
        </form>
        {aiBusy && <p className="mt-2 text-xs text-muted">AI가 다시 쓰고 검수하는 중이에요 (10~30초)</p>}
      </div>
    </section>
  );
}

function SlotField({
  label,
  value,
  max,
  flagged,
  rows,
  onChange,
}: {
  label: string;
  value: string;
  max?: number;
  flagged: boolean;
  rows: number;
  onChange: (v: string) => void;
}) {
  const n = len(value);
  const over = max != null && n > max;
  return (
    <label className="block text-sm">
      <span className="mb-1 flex justify-between text-muted">
        {label}
        {max != null && <span className={cx(over && "font-semibold text-bad")}>{n}/{max}</span>}
      </span>
      <Textarea
        value={value}
        rows={rows}
        onChange={(e) => onChange(e.target.value)}
        className={cx("min-h-0! text-[15px] text-ink", (over || flagged) && "border-bad")}
      />
    </label>
  );
}

function RejectionBox({ rejected, busy, onAccept }: { rejected: Rejection; busy: boolean; onAccept: () => void }) {
  const box = useRef<HTMLDivElement>(null);
  // 카드 목록 아래에 뜨므로 보이는 곳으로 끌어온다
  // 중괄호로 감싼다: 최신 브라우저의 scrollIntoView는 Promise를 돌려줘서, 그대로 돌려주면 React가 정리 함수로 알고 화면이 깨진다
  useEffect(() => {
    box.current?.scrollIntoView({ behavior: "smooth", block: "center" });
  }, []);
  const hard = rejected.problems.length > 0;
  const list = hard ? rejected.problems : rejected.warnings;
  return (
    <div
      ref={box}
      className={cx("scroll-mb-24 rounded-2xl border p-4", hard ? "border-bad/40 bg-bad/5" : "border-warn/40 bg-warn/5")}
    >
      <p className="font-bold">{hard ? "이대로는 저장할 수 없어요" : "법규 검수에서 확인이 필요해요"}</p>
      <p className="mb-3 text-sm text-muted">
        {hard ? "아래 문장을 고친 뒤 다시 저장해주세요." : "AI 검수가 지적한 문장이에요. 맞는 내용이라면 그대로 저장할 수 있어요."}
      </p>
      <ul className="space-y-2 text-sm">
        {list.map((p, i) => (
          <li key={i} className="rounded-xl bg-background p-3">
            <span className="mr-1.5 text-muted">{p.card ? `${p.card}번 카드` : p.slot === "hashtags" ? "해시태그" : "캡션"}</span>
            <Chip tone={hard ? "bad" : "warn"}>{p.rule}</Chip>
            <p className="mt-1">{p.reason}</p>
            {p.suggestion && <p className="mt-0.5 text-muted">예: {p.suggestion}</p>}
          </li>
        ))}
      </ul>
      {!hard && (
        <Button variant="secondary" className="mt-3 w-full" busy={busy} onClick={onAccept}>
          확인했어요, 그대로 저장
        </Button>
      )}
    </div>
  );
}
