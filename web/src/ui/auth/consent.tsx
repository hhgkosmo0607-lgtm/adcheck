"use client";

import { useRepositories } from "@/application/repositories";
import { checkRequired, EMPTY_CONSENT, type ConsentInput } from "@/application/auth/consent";

import { useState } from "react";
import { Button, Card, ErrorText } from "@/ui/shared";

export function ConsentChecks({ value, onChange }: { value: ConsentInput; onChange: (v: ConsentInput) => void }) {
  const items: { key: keyof ConsentInput; label: string }[] = [
    { key: "terms", label: "(필수) 이용약관에 동의합니다. 최종 게시 책임은 사용자에게 있고, AI 결과물은 직접 확인해야 합니다." },
    { key: "privacy", label: "(필수) 개인정보 수집·이용에 동의합니다." },
    { key: "age14", label: "(필수) 만 14세 이상입니다." },
    { key: "marketing", label: "(선택) 새 기능·혜택 소식을 이메일로 받겠습니다." },
  ];
  const all = items.every((it) => value[it.key]);
  return (
    <div className="space-y-2 text-sm">
      {/* 전체 동의: 한 번에 모두 체크하거나 해제한다 (선택 항목 포함, 하나라도 빠지면 해제 상태로 보인다) */}
      <label className="flex items-start gap-2 border-b border-line pb-2.5 font-semibold">
        <input
          type="checkbox"
          className="mt-1"
          checked={all}
          onChange={(e) => onChange({ terms: e.target.checked, privacy: e.target.checked, age14: e.target.checked, marketing: e.target.checked })}
        />
        <span>전체 동의 (선택 항목 포함)</span>
      </label>
      {items.map((it) => (
        <label key={it.key} className="flex items-start gap-2">
          <input
            type="checkbox"
            className="mt-1"
            checked={value[it.key]}
            onChange={(e) => onChange({ ...value, [it.key]: e.target.checked })}
          />
          <span>{it.label}</span>
        </label>
      ))}
    </div>
  );
}

/** 동의 기록이 없는 사용자에게 화면 대신 보여준다. */
export function ConsentGate({ onDone }: { onDone: () => void }) {
  const repositories = useRepositories();
  const [value, setValue] = useState<ConsentInput>(EMPTY_CONSENT);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<unknown>(null);

  return (
    <div className="mx-auto max-w-sm py-10">
      <Card>
        <h1 className="mb-1 text-lg font-bold">약관 동의</h1>
        <p className="mb-4 text-sm text-muted">Briefly를 쓰려면 아래 필수 항목에 동의해주세요.</p>
        <form
          className="space-y-4"
          onSubmit={async (e) => {
            e.preventDefault();
            setBusy(true);
            setError(null);
            try {
              checkRequired(value);
              await repositories.account.saveConsent(value);
              onDone();
            } catch (err) {
              setError(err);
            } finally {
              setBusy(false);
            }
          }}
        >
          <ConsentChecks value={value} onChange={setValue} />
          <ErrorText error={error} />
          <Button type="submit" busy={busy} className="w-full">
            동의하고 시작하기
          </Button>
        </form>
      </Card>
    </div>
  );
}
