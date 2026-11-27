"use client";

import { useState } from "react";
import { Button, ErrorText, Field, Input, Textarea } from "@/ui/shared";
import type { Brand } from "@/application/shared/types";
import type { ShopInput } from "@/application/brand/ports";
import { canAddNotice, cleanNotices, NOTICE_LENGTH, NOTICE_MAX, noticesOf, termsOf } from "@/domain/shop/shop";

const DEFAULT_COLOR = "#1857f0";

/**
 * 브랜드 설정의 글 칸: 이름·타깃·말투·쓰지 않을 표현·필수 고지·대표 색. 한 번에 저장한다.
 * onSubmit이 false를 돌려주면 서버가 필수 고지를 아직 저장하지 않는다는 뜻이라 따로 알린다.
 */
export function BrandForm({
  initial,
  submitLabel,
  onSubmit,
}: {
  initial?: Brand;
  submitLabel: string;
  onSubmit: (input: ShopInput) => Promise<boolean | void>;
}) {
  const [name, setName] = useState(initial?.name ?? "");
  const [target, setTarget] = useState(initial?.target ?? "");
  const [personality, setPersonality] = useState(initial?.tone?.personality ?? "");
  const [honorific, setHonorific] = useState(initial?.tone?.honorific ?? true);
  const [emoji, setEmoji] = useState(initial?.tone?.emoji ?? false);
  const [forbidden, setForbidden] = useState((initial?.forbiddenTerms ?? []).join(", "));
  const [notices, setNotices] = useState<string[]>(() => noticesOf(initial));
  /** 줄을 더한 직후에는 새 줄에 바로 적을 수 있게 초점을 옮긴다 */
  const [added, setAdded] = useState(false);
  const [color, setColor] = useState(initial?.design?.primaryColor ?? "");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<unknown>(null);
  const [saved, setSaved] = useState<"all" | "without-notices" | null>(null);

  async function submit(e: React.FormEvent) {
    e.preventDefault();
    setBusy(true);
    setError(null);
    setSaved(null);
    try {
      const requiredNotices = cleanNotices(notices);
      const kept = await onSubmit({
        name: name.trim(),
        target: target.trim() || undefined,
        tone: { ...initial?.tone, honorific, emoji, personality: personality.trim() || undefined },
        category: initial?.category ?? "GENERAL",
        forbiddenTerms: termsOf(forbidden),
        // 광고 제작에서 고른 나머지 디자인 값(글 배치 등)은 그대로 보존한다
        design: color ? { ...initial?.design, primaryColor: color } : initial?.design,
        requiredNotices,
      });
      setNotices(requiredNotices);
      setSaved(kept === false && requiredNotices.length > 0 ? "without-notices" : "all");
    } catch (err) {
      setError(err);
    } finally {
      setBusy(false);
    }
  }

  return (
    <form onSubmit={submit} className="space-y-8">
      <div className="space-y-4">
        <Field label="브랜드 이름 *">
          <Input required maxLength={60} value={name} onChange={(e) => setName(e.target.value)} />
        </Field>
        <Field label="타깃" hint="주로 누구에게 파는지. 제품마다 다르면 제품의 기본 정보에서 바꿀 수 있어요">
          <Input maxLength={200} placeholder="20대 후반 직장인 여성" value={target} onChange={(e) => setTarget(e.target.value)} />
        </Field>
      </div>

      <fieldset className="space-y-3">
        <legend className="mb-1 text-[15px] font-bold">말투</legend>
        <Field label="글의 느낌">
          <Input maxLength={40} placeholder="친근함" value={personality} onChange={(e) => setPersonality(e.target.value)} />
        </Field>
        <div className="flex flex-wrap gap-x-6 gap-y-1">
          <label className="flex min-h-10 items-center gap-2 text-[15px]">
            <input type="checkbox" checked={honorific} onChange={(e) => setHonorific(e.target.checked)} />
            존댓말로 쓰기
          </label>
          <label className="flex min-h-10 items-center gap-2 text-[15px]">
            <input type="checkbox" checked={emoji} onChange={(e) => setEmoji(e.target.checked)} />
            이모지 쓰기
          </label>
        </div>
      </fieldset>

      <Field label="쓰지 않을 표현" hint="쉼표로 나눠 적어요. 경쟁사 이름처럼 글에 나오면 안 되는 말. 글에 나오면 검수에서 걸려요">
        <Textarea className="min-h-20" value={forbidden} onChange={(e) => setForbidden(e.target.value)} />
      </Field>

      <fieldset>
        <legend className="text-[15px] font-bold">필수 고지</legend>
        <p className="mt-1 mb-3 text-sm text-muted">글 끝에 꼭 넣어야 하는 문장이에요. 만들기에서 넣을 것을 골라요. 예: “개인차가 있을 수 있어요”, “부가세 별도”</p>
        <ul className="space-y-2">
          {notices.map((line, i) => (
            <li key={i} className="flex gap-2">
              <Input aria-label={`필수 고지 ${i + 1}`} maxLength={NOTICE_LENGTH} value={line} placeholder="예: 부가세 별도" autoFocus={added && i === notices.length - 1}
                onChange={(e) => setNotices(notices.map((v, j) => (j === i ? e.target.value : v)))} />
              <Button type="button" variant="ghost" aria-label={`필수 고지 ${i + 1} 지우기`} onClick={() => setNotices(notices.filter((_, j) => j !== i))}>지우기</Button>
            </li>
          ))}
        </ul>
        {canAddNotice(notices)
          ? <Button type="button" variant="secondary" size="sm" className="mt-2" onClick={() => { setAdded(true); setNotices([...notices, ""]); }}>+ 줄 더하기</Button>
          : <p className="mt-2 text-xs text-muted">필수 고지는 {NOTICE_MAX}줄까지 넣을 수 있어요</p>}
      </fieldset>

      <fieldset>
        <legend className="text-[15px] font-bold">대표 색</legend>
        <p className="mt-1 mb-3 text-sm text-muted">인스타 광고 카드와 상세페이지의 강조 색으로 써요.</p>
        <div className="flex flex-wrap items-center gap-3">
          <input type="color" aria-label="대표 색 고르기" value={color || DEFAULT_COLOR} onChange={(e) => setColor(e.target.value)}
            className="h-11 w-14 cursor-pointer rounded-lg border border-line bg-surface p-1" />
          <span className="text-sm text-muted">{color ? color.toUpperCase() : "아직 고르지 않았어요 (기본 색)"}</span>
        </div>
      </fieldset>

      <ErrorText error={error} />
      <div className="flex flex-wrap items-center gap-3">
        <Button type="submit" busy={busy}>
          {submitLabel}
        </Button>
        {saved === "all" && <span role="status" className="text-sm text-ok">저장했어요</span>}
        {saved === "without-notices" && (
          <span role="status" className="text-sm text-warn">다른 칸은 저장했어요. 필수 고지는 서버가 아직 저장하지 않아 다시 열면 비어 있어요</span>
        )}
      </div>
    </form>
  );
}
