"use client";

import { useRepositories } from "@/application/repositories";
import { useState } from "react";
import { useConfirm } from "@/ui/shared/confirm";
import { Button, Chip, ErrorText, Spinner } from "@/ui/shared";
import { useLoad } from "@/application/shared/use-load";

const STATUS_TONE = { CONNECTED: "ok", NEEDS_REFRESH: "warn", EXPIRED: "bad", DISCONNECTED: "neutral" } as const;
const STATUS_LABEL = { CONNECTED: "연결됨", NEEDS_REFRESH: "갱신 필요", EXPIRED: "만료", DISCONNECTED: "해제됨" } as const;

export function InstagramPanel({ brandId }: { brandId: string }) {
  const repositories = useRepositories();
  const { data: acc, loading, error, reload } = useLoad(() => repositories.brand.instagram(brandId), [brandId]);
  const ask = useConfirm();
  const [busy, setBusy] = useState(false);
  const [actionError, setActionError] = useState<unknown>(null);

  async function connect() {
    setBusy(true);
    setActionError(null);
    try {
      const { url } = await repositories.brand.connectInstagram({ brandId });
      repositories.browser.navigate(url!);
    } catch (err) {
      setActionError(err);
      setBusy(false);
    }
  }

  if (loading) return <Spinner small />;
  if (error) return <ErrorText error={error} />;

  if (!acc) {
    return (
      <div className="space-y-3">
        <p className="text-sm text-muted">
          프로페셔널(크리에이터·비즈니스) 인스타 계정을 연결하면 바로 게시할 수 있어요. 기본 정보 읽기와 콘텐츠 게시 권한만 받습니다.
        </p>
        <Button onClick={connect} busy={busy}>
          인스타 연결
        </Button>
        <ErrorText error={actionError} />
      </div>
    );
  }

  const status = (acc.status ?? "CONNECTED") as keyof typeof STATUS_LABEL;
  return (
    <div className="space-y-4">
      <div className="flex items-center gap-3">
        {acc.profilePictureUrl ? (
          // eslint-disable-next-line @next/next/no-img-element -- 인스타 프로필 사진
          <img src={acc.profilePictureUrl} alt="" className="h-12 w-12 rounded-full object-cover" />
        ) : (
          <span className="h-12 w-12 rounded-full bg-line" />
        )}
        <div>
          <p className="font-bold">@{acc.username}</p>
          <div className="mt-0.5 flex items-center gap-2">
            <Chip tone={STATUS_TONE[status]}>{STATUS_LABEL[status]}</Chip>
            {acc.expiresAt && <span className="text-xs text-muted">~{new Date(acc.expiresAt).toLocaleDateString("ko-KR")}</span>}
          </div>
        </div>
      </div>
      <div>
        <span className="mb-1.5 block text-sm font-semibold">계정 성격</span>
        <div className="flex gap-2">
          {(["OFFICIAL", "PROMOTION"] as const).map((n) => (
            <button
              key={n}
              className={`rounded-full border px-3 py-1 text-sm ${acc.nature === n ? "border-accent bg-tint font-semibold text-accent-strong" : "border-line"}`}
              onClick={async () => {
                await repositories.brand.setInstagramNature({ brandId }, { nature: n });
                void reload();
              }}
            >
              {n === "OFFICIAL" ? "브랜드 공식 계정" : "홍보·협찬 계정"}
            </button>
          ))}
        </div>
        {acc.nature === "PROMOTION" && (
          <p className="mt-2 text-xs text-muted">홍보·협찬 계정은 캡션 첫 줄에 &apos;광고&apos; 표시가 자동으로 들어가고 지울 수 없어요.</p>
        )}
      </div>
      {/* 간편 모드: 만들자마자 자동 게시. 기본은 끔 */}
      <label className="flex items-start gap-3 rounded-xl border border-line p-3">
        <input
          type="checkbox"
          className="mt-1 h-4 w-4 accent-[var(--color-ink)]"
          checked={!!acc.autoPublish}
          onChange={async (e) => {
            const enabled = e.target.checked;
            if (
              enabled &&
              !(await ask({
                title: "자동 게시를 켤까요?",
                message: "광고가 완성되면 확인 없이 바로 이 계정에 공개 게시돼요. 법규 검수를 통과한 광고만 올라가요.",
                confirmLabel: "켜기",
              }))
            )
              return;
            try {
              await repositories.brand.setAutoPublish({ brandId }, { enabled });
              void reload();
            } catch (err) {
              setActionError(err);
            }
          }}
        />
        <span className="text-sm">
          <span className="font-semibold">완성되면 자동으로 게시</span>
          <span className="mt-0.5 block text-xs text-muted">
            법규 검수를 통과하고 확인할 문장이 없을 때만 올라가요. 아니면 결과 화면에서 직접 올려주세요. 게시 책임은 사용자에게 있어요.
          </span>
        </span>
      </label>
      <div className="flex gap-2">
        {status !== "CONNECTED" && (
          <Button onClick={connect} busy={busy}>
            다시 연결
          </Button>
        )}
        <Button
          variant="danger"
          onClick={async () => {
            const ok = await ask({
              title: "인스타 연결을 끊을까요?",
              message: "저장된 토큰은 바로 지워져요.",
              confirmLabel: "연결 끊기",
              danger: true,
            });
            if (!ok) return;
            await repositories.brand.disconnectInstagram({ brandId });
            void reload();
          }}
        >
          연결 해제
        </Button>
      </div>
      <p className="text-xs text-muted">인스타 쪽 권한까지 끊으려면 인스타 설정 &gt; 앱 및 웹사이트에서 해제해주세요.</p>
      <ErrorText error={actionError} />
    </div>
  );
}
