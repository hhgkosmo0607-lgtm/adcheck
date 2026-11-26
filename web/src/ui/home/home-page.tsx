"use client";

import { useRepositories } from "@/application/repositories";
import { DeleteButton, adDeleteMessage } from "@/ui/shared/delete-button";
import Link from "next/link";
import { Card, Chip, cx, ErrorText, LinkButton, PageTitle, Spinner } from "@/ui/shared";
import { useLoad } from "@/application/shared/use-load";
import { HOME_STEPS, nextStep, recentFirst, stepState } from "@/domain/home/next-step";
import { readFacts, storeCounts, type StoreCounts } from "@/domain/product/facts";
import { formatWhen, kindLabel, statusLabel, statusTone, summaryCheck } from "@/domain/page/page";
import type { PageSummary } from "@/domain/page/types";
import { STATUS } from "@/domain/shared/labels";
import type { ProductSummary, RequestSummary } from "@/application/shared/types";

/** 인스타 광고 묶음: 사용자가 다음에 할 일 순서대로 */
const GROUPS: { title: string; tone: "warn" | "accent" | "ok" | "bad" | "neutral"; match: (r: RequestSummary) => boolean }[] = [
  { title: "답변이 필요해요", tone: "warn", match: (r) => r.status === "NEEDS_INPUT" },
  { title: "확인하고 올려 주세요", tone: "accent", match: (r) => r.status === "DONE" && !r.published },
  { title: "만드는 중", tone: "neutral", match: (r) => r.status === "QUEUED" || r.status === "RUNNING" },
  { title: "만들지 못했어요", tone: "bad", match: (r) => r.status === "FAILED" },
  { title: "게시 완료", tone: "ok", match: (r) => r.status === "DONE" && !!r.published },
];

/** 홈에서 사실·글 목록을 읽어 올 제품 수 (최근 고친 제품부터). 제품마다 따로 부르므로 적게 둔다 */
const PAGE_PRODUCTS = 8;
const RECENT_PAGES = 6;

type MadePage = PageSummary & { productName?: string };
type StoreProduct = ProductSummary & { counts?: StoreCounts };

/** 홈: 다음 할 일 하나(제품 추가 → 사실 넣기 → 확정 대기 확인 → 만들기)와 최근 만든 것. */
export default function HomePage() {
  const repositories = useRepositories();
  const { data, error, loading, reload } = useLoad(async () => {
    const [brands, requests] = await Promise.all([repositories.brand.list(), repositories.request.list()]);
    const summaries = (await Promise.all(brands.map((b) => repositories.product.list({ brandId: b.id! })))).flat();
    const looked = summaries.slice(0, PAGE_PRODUCTS);
    // 확정 대기 수와 글 목록은 제품별로만 읽을 수 있다. 못 읽은 제품은 건너뛴다 (홈 전체를 막지 않는다)
    const [facts, lists] = await Promise.all([
      Promise.all(looked.map((p) => repositories.product.get({ id: p.id! }).then((d) => readFacts(d.facts), () => null))),
      Promise.all(looked.map((p) =>
        repositories.page.list({ productId: p.id! }).then((pages): MadePage[] => pages.map((page) => ({ ...page, productName: p.name })), (): MadePage[] => []))),
    ]);
    const products: StoreProduct[] = summaries.map((p, i) => ({ ...p, counts: storeCounts(p, facts[i] ?? null) }));
    return { requests, products, pages: recentFirst(lists.flat(), RECENT_PAGES) };
  });

  if (loading) return <Spinner />;
  if (error) return <ErrorText error={error} />;
  const { requests } = data!;
  const products: StoreProduct[] = data!.products ?? [];
  const pages: MadePage[] = data!.pages ?? [];

  const next = nextStep(products.map((p) => ({ id: p.id!, name: p.name, confirmed: p.counts?.confirmed ?? p.factCount ?? 0, pending: p.counts?.pending ?? 0 })));
  const made = requests.length + pages.length;
  const ready = next.step === "make";

  return (
    <>
      <PageTitle title="홈" sub="다음 할 일과 최근 만든 것" action={ready && made > 0 && <LinkButton href={next.href}>{next.cta}</LinkButton>} />
      <div className="space-y-10">
        {!(ready && made > 0) && (
          <Card className={cx(made > 0 && "flex flex-wrap items-center justify-between gap-x-6 gap-y-4")}>
            <div className="min-w-0">
              <h2 className="text-lg font-bold">{next.title}</h2>
              <p className="mt-1 text-[15px] text-muted">{next.body}</p>
            </div>
            {/* 아직 아무것도 만들지 않았으면 전체 순서를 같이 보인다 */}
            {made === 0 && (
              <ol className="mt-5 space-y-3">
                {HOME_STEPS.map((s, i) => {
                  const state = stepState(s.step, next.step);
                  return (
                    <li key={s.step} className="flex items-center gap-3" aria-current={state === "now" ? "step" : undefined}>
                      <span className={cx(
                        "flex h-6 w-6 shrink-0 items-center justify-center rounded-full text-xs font-bold",
                        state === "done" ? "bg-ok/10 text-ok" : state === "now" ? "bg-accent text-accent-ink" : "bg-wash text-muted",
                      )}>
                        {state === "done" ? <span aria-label="끝남">✓</span> : i + 1}
                      </span>
                      <span className={cx("text-[15px]", state === "later" && "text-muted", state === "now" && "font-bold")}>{s.title}</span>
                    </li>
                  );
                })}
              </ol>
            )}
            <LinkButton href={next.href} className={cx(made === 0 && "mt-6")}>{next.cta}</LinkButton>
          </Card>
        )}

        {products.length > 0 && (
          <section aria-labelledby="home-products">
            <div className="mb-3 flex items-center justify-between gap-3">
              <h2 id="home-products" className="text-lg font-bold">내 저장소</h2>
              <Link href="/store" className="flex min-h-10 items-center text-sm font-semibold text-accent hover:text-accent-strong hover:underline">모두 보기</Link>
            </div>
            <ul className="grid gap-3 sm:grid-cols-2 xl:grid-cols-3">
              {products.slice(0, 6).map((p) => (
                <li key={p.id}>
                  <Link href={`/products/${p.id}`} className="flex min-h-16 items-center gap-3 rounded-2xl border border-line p-3 hover:border-accent">
                    {p.thumbnailUrl ? (
                      // eslint-disable-next-line @next/next/no-img-element -- 서명된 주소
                      <img src={p.thumbnailUrl} alt="" className="h-11 w-11 shrink-0 rounded-lg object-cover" />
                    ) : (
                      <span className="h-11 w-11 shrink-0 rounded-lg bg-wash" />
                    )}
                    <span className="min-w-0 flex-1">
                      <span className="block truncate font-semibold">{p.name}</span>
                      <span className="block text-xs text-muted">확정 사실 {p.counts?.confirmed ?? p.factCount ?? 0}개 · 사진 {p.photoCount ?? 0}장</span>
                    </span>
                    {(p.counts?.pending ?? 0) > 0 && <Chip tone="warn">확정 대기 {p.counts!.pending}</Chip>}
                  </Link>
                </li>
              ))}
            </ul>
          </section>
        )}

        {pages.length > 0 && (
          <section aria-labelledby="home-pages">
            <h2 id="home-pages" className="mb-3 text-lg font-bold">최근 만든 블로그 글·상세페이지</h2>
            <ul className="divide-y divide-line rounded-2xl border border-line">
              {pages.map((p) => {
                const check = summaryCheck(p);
                return (
                  <li key={p.id}>
                    <Link href={`/pages/${p.id}`} className="flex min-h-14 flex-wrap items-center gap-x-3 gap-y-1 px-4 py-3 hover:bg-wash">
                      <span className="min-w-0 flex-1 basis-48">
                        <span className="block truncate text-[15px] font-semibold">{p.title || "제목 없음"}</span>
                        <span className="block truncate text-xs text-muted">{kindLabel(p.kind)} · {p.productName} · {formatWhen(p.createdAt)}</span>
                      </span>
                      {check ? <Chip tone={check.tone}>{check.label}</Chip> : <Chip tone={statusTone(p.status)}>{statusLabel(p.status)}</Chip>}
                    </Link>
                  </li>
                );
              })}
            </ul>
          </section>
        )}

        {requests.length > 0 && (
          <section aria-labelledby="home-ads" className="space-y-6">
            <h2 id="home-ads" className="text-lg font-bold">인스타 광고</h2>
            {GROUPS.map((g) => {
              const items = requests.filter(g.match);
              if (items.length === 0) return null;
              return (
                <div key={g.title}>
                  <h3 className="mb-3 flex items-center gap-2 text-[15px] font-semibold">
                    {g.title} <Chip tone={g.tone}>{items.length}</Chip>
                  </h3>
                  <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 xl:grid-cols-4">
                    {items.map((r) => (
                      <div key={r.id} className="space-y-1">
                        <RequestTile r={r} />
                        <DeleteButton compact label="광고 삭제" message={adDeleteMessage}
                          onDelete={() => repositories.request.remove({ id: r.id! })}
                          onDeleted={() => void reload()} />
                      </div>
                    ))}
                  </div>
                </div>
              );
            })}
          </section>
        )}
      </div>
    </>
  );
}

function RequestTile({ r }: { r: RequestSummary }) {
  return (
    <Link href={`/requests/${r.id}`} className="group block overflow-hidden rounded-2xl border border-line bg-surface hover:border-accent">
      <div className="aspect-[4/5] bg-wash">
        {r.thumbnailUrl ? (
          // eslint-disable-next-line @next/next/no-img-element -- 서명된 주소라 이미지 최적화를 거치지 않는다
          <img src={r.thumbnailUrl} alt="" className="h-full w-full object-cover" />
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
