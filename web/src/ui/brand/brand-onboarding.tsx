"use client";

import { useRepositories } from "@/application/repositories";
import { useState } from "react";
import { Button, Card, ErrorText, Input } from "@/ui/shared";
import type { Brand } from "@/application/shared/types";

/** 브랜드를 하나 더 만들 때: 이름만 받는다. 말투·색·로고는 기본값으로 두고 나중에 브랜드 설정에서 바꾼다. */
export function BrandOnboarding({ onCreated }: { onCreated: (brand: Brand) => void }) {
  const repositories = useRepositories();
  const [name, setName] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<unknown>(null);

  async function submit(e: React.FormEvent) {
    e.preventDefault();
    setBusy(true);
    setError(null);
    try {
      const brand = await repositories.brand.create({ name: name.trim(), tone: { honorific: true, emoji: false, personality: "친근함" }, category: "GENERAL" });
      onCreated(brand);
    } catch (err) {
      setError(err);
      setBusy(false);
    }
  }

  return (
    <Card className="max-w-md">
      <h1 className="text-xl font-bold">브랜드 이름을 알려 주세요</h1>
      <p className="mt-1 mb-5 text-sm text-muted">말투·색·로고는 기본값으로 시작하고, 나중에 브랜드 설정에서 바꿀 수 있어요.</p>
      <form onSubmit={submit} className="space-y-3">
        <Input required maxLength={60} aria-label="브랜드 이름" placeholder="예: 온기로" value={name} onChange={(e) => setName(e.target.value)} autoFocus />
        <ErrorText error={error} />
        <Button type="submit" busy={busy} disabled={!name.trim()} className="w-full">
          브랜드 만들기
        </Button>
      </form>
    </Card>
  );
}
