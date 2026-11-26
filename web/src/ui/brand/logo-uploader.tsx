"use client";

import { useRepositories } from "@/application/repositories";
import { useRef, useState } from "react";
import { Button, ErrorText } from "@/ui/shared";
import { PHOTO_UPLOAD_HINT } from "@/domain/product/photo-upload";

/** 로고. 표지·구매 안내 카드에 들어간다. 없어도 광고는 만들어진다. */
export function LogoUploader({ brandId, logoUrl, onChange }: { brandId: string; logoUrl?: string | null; onChange: () => void }) {
  const repositories = useRepositories();
  const input = useRef<HTMLInputElement>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<unknown>(null);

  async function upload(files: FileList | null) {
    const f = files?.[0];
    if (!f) return;
    setBusy(true);
    setError(null);
    try {
      await repositories.brand.uploadLogo(brandId, f);
      onChange();
    } catch (err) {
      setError(err);
    } finally {
      setBusy(false);
      if (input.current) input.current.value = "";
    }
  }

  return (
    <div className="space-y-2">
      <div className="flex items-center gap-4">
        <div className="flex h-20 w-20 items-center justify-center overflow-hidden rounded-xl border border-line bg-background">
          {logoUrl ? (
            // eslint-disable-next-line @next/next/no-img-element -- 서명된 주소
            <img src={logoUrl} alt="로고" className="max-h-full max-w-full object-contain" />
          ) : (
            <span className="text-xs text-muted">로고 없음</span>
          )}
        </div>
        <div className="flex gap-2">
          <Button variant="secondary" busy={busy} onClick={() => input.current?.click()}>
            {logoUrl ? "바꾸기" : "로고 올리기"}
          </Button>
          {logoUrl && (
            <Button
              variant="ghost"
              onClick={async () => {
                await repositories.brand.removeLogo({ id: brandId });
                onChange();
              }}
            >
              빼기
            </Button>
          )}
        </div>
      </div>
      <input ref={input} type="file" accept="image/png,image/jpeg,image/webp" hidden onChange={(e) => upload(e.target.files)} />
      <p className="text-xs text-muted">배경이 투명한 PNG가 가장 잘 보여요.</p>
      <p className="text-xs text-muted">{PHOTO_UPLOAD_HINT}</p>
      <ErrorText error={error} />
    </div>
  );
}
