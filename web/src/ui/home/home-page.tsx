"use client";

import { useRepositories } from "@/application/repositories";
import { DeleteButton, adDeleteMessage } from "@/ui/shared/delete-button";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { BrandOnboarding } from "@/ui/brand/brand-onboarding";
import { Chip, Empty, ErrorText, LinkButton, PageTitle, Spinner } from "@/ui/shared";
import { useLoad } from "@/application/shared/use-load";
import { STATUS } from "@/domain/shared/labels";
import type { RequestSummary } from "@/application/shared/types";

/** 현황판 묶음: 사용자가 다음에 할 일 순서대로 */
const GROUPS: { title: string; tone: "warn" | "accent" | "ok" | "bad" | "neutral"; match: (r: RequestSummary) => boolean }[] = [
  { title: "답변이 필요해요", tone: "warn", match: (r) => r.status === "NEEDS_INPUT" },
  { title: "게시 전 · 확인하고 올려주세요", tone: "accent", match: (r) => r.status === "DONE" && !r.published },
  { title: "만드는 중", tone: "neutral", match: (r) => r.status === "QUEUED" || r.status === "RUNNING" },
  { title: "실패", tone: "bad", match: (r) => r.status === "FAILED" },
  { title: "게시 완료", tone: "ok", match: (r) => r.status === "DONE" && !!r.published },
];

export default function HomePage() {
  const repositories = useRepositories();
  const router = useRouter();
  const { data, error, loading, reload } = useLoad(async () => {
    const [brands, requests] = await Promise.all([repositories.brand.list(), repositories.request.list()]);
    return { brands, requests };
  });

  if (loading) return <Spinner />;
  if (error) return <ErrorText error={error} />;
  const { brands, requests } = data!;

  if (brands.length === 0) {
    return <BrandOnboarding onCreated={(b) => router.push(`/brands/${b.id}?welcome=1`)} />;
  }

  return (
    <>
      <PageTitle title="현황판" sub={brands.map((b) => b.name).join(", ")} action={<LinkButton href="/new">광고 만들기</LinkButton>} />
      {requests.length === 0 ? (
        <Empty>
          아직 만든 광고가 없어요.
          <br />
          <Link href="/new" className="font-semibold text-accent">
            첫 광고 만들기 →
          </Link>
        </Empty>
      ) : (
        <div className="space-y-8">
          {GROUPS.map((g) => {
            const items = requests.filter(g.match);
            if (items.length === 0) return null;
            return (
              <section key={g.title}>
                <h2 className="mb-3 flex items-center gap-2 font-bold">
                  {g.title} <Chip tone={g.tone}>{items.length}</Chip>
                </h2>
                <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-4">
                  {items.map((r) => (
                    <div key={r.id} className="space-y-2">
                      <RequestTile r={r} />
                      <DeleteButton compact label="광고 삭제" message={adDeleteMessage}
                        onDelete={() => repositories.request.remove({ id: r.id! })}
                        onDeleted={() => void reload()} />
                    </div>
                  ))}
                </div>
              </section>
            );
          })}
        </div>
      )}
    </>
  );
}

function RequestTile({ r }: { r: RequestSummary }) {
  return (
    <Link href={`/requests/${r.id}`} className="group block overflow-hidden rounded-2xl border border-line bg-surface">
      <div className="aspect-[4/5] bg-line/40">
        {r.thumbnailUrl ? (
          // eslint-disable-next-line @next/next/no-img-element -- 서명된 주소라 이미지 최적화를 거치지 않는다
          <img src={r.thumbnailUrl} alt="" className="h-full w-full object-cover transition group-hover:scale-[1.02]" />
        ) : (
          <div className="flex h-full items-center justify-center text-sm text-muted">{STATUS[r.status ?? ""]}</div>
        )}
      </div>
      <div className="p-3">
        {r.published && <span className="mb-1 inline-block rounded-full bg-ok/10 px-2 py-0.5 text-[11px] font-semibold text-ok">게시됨</span>}
        <p className="truncate text-sm font-semibold">{r.productName ?? "제품 없음"}</p>
        {r.rawText && <p className="line-clamp-1 text-xs text-muted">{r.rawText}</p>}
        <p className="mt-1 text-xs text-muted">{r.createdAt ? new Date(r.createdAt).toLocaleString("ko-KR") : ""}</p>
      </div>
    </Link>
  );
}
