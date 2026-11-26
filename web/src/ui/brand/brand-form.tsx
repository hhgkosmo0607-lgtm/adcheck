"use client";

import { useState } from "react";
import { Button, ErrorText, Field, Input } from "@/ui/shared";
import type { Brand, BrandInput } from "@/application/shared/types";

/** 브랜드 설정: 이름·기본 타깃·금지 표현. 말투·색은 광고 제작에서 고르고, 제품 정보는 제품에 있다. */
export function BrandForm({
  initial,
  submitLabel,
  onSubmit,
}: {
  initial?: Brand;
  submitLabel: string;
  onSubmit: (input: BrandInput) => Promise<void>;
}) {
  const [name, setName] = useState(initial?.name ?? "");
  const [target, setTarget] = useState(initial?.target ?? "");
  const [forbidden, setForbidden] = useState((initial?.forbiddenTerms ?? []).join(", "));
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<unknown>(null);
  const [saved, setSaved] = useState(false);

  async function submit(e: React.FormEvent) {
    e.preventDefault();
    setBusy(true);
    setError(null);
    setSaved(false);
    try {
      await onSubmit({
        name: name.trim(),
        target: target.trim() || undefined,
        // 말투·색은 광고 제작에서 고른다. 여기서는 저장된 값을 그대로 보존한다
        tone: initial?.tone,
        category: "GENERAL",
        forbiddenTerms: forbidden.split(",").map((s) => s.trim()).filter(Boolean),
        design: initial?.design,
      });
      setSaved(true);
    } catch (err) {
      setError(err);
    } finally {
      setBusy(false);
    }
  }

  return (
    <form onSubmit={submit} className="space-y-4">
      <Field label="브랜드명 *">
        <Input required maxLength={60} value={name} onChange={(e) => setName(e.target.value)} />
      </Field>
      <Field label="기본 타깃" hint="제품마다 다르면 광고 만들 때 바꿀 수 있어요">
        <Input maxLength={200} placeholder="20대 후반 직장인 여성" value={target} onChange={(e) => setTarget(e.target.value)} />
      </Field>
      <Field label="금지 표현" hint="쉼표로 구분. 경쟁사 이름 등 광고에 쓰면 안 되는 말. 비워둬도 돼요">
        <Input value={forbidden} onChange={(e) => setForbidden(e.target.value)} />
      </Field>
      <p className="text-xs text-muted">품목 분류: 일반. 화장품은 광고를 만들 때 ‘화장품’ 장르를 고르면 화장품법 기준으로 검수해요. 건강기능식품·식품은 준비 중이에요.</p>
      <ErrorText error={error} />
      <div className="flex items-center gap-3">
        <Button type="submit" busy={busy}>
          {submitLabel}
        </Button>
        {saved && <span className="text-sm text-ok">저장했어요</span>}
      </div>
    </form>
  );
}
