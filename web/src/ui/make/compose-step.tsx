"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import { useCredits } from "@/application/account/use-credits";
import { useRepositories } from "@/application/repositories";
import { useLoad } from "@/application/shared/use-load";
import { adHref, composeProblem, compositionSummary, keepComposition, OUTPUTS, pageOutputs, pageRequests, restoreComposition, resultHref, selectedCategory, startComposition, toggle, wantsAd, wantsDetail, type Category, type Composition, type PageOutput } from "@/domain/make/make";
import { creditsHint, creditsProblem, remainingCredits } from "@/domain/account/credits";
import { confirmedFacts, groupFacts, readFacts } from "@/domain/product/facts";
import { displayPrice } from "@/domain/product/price";
import type { PageCategoryOption } from "@/domain/page/types";
import type { StoreFact } from "@/domain/product/store-types";
import { noticesOf } from "@/domain/shop/shop";
import { Button, cx, Empty, ErrorText, Field, Input, LinkButton, Spinner, Textarea } from "@/ui/shared";
import { FactSource } from "@/ui/shared/fact-source";

/**
 * 2단계: 내용 구성. 만들 결과물 / 넣을 사실 / 필수 고지 / 꼭 넣을 내용 / 가격 넣기 / 말투 메모.
 * 넓은 화면에서는 오른쪽에 요약과 "만들기"가 따라온다.
 */
export function ComposeStep({ productId }: { productId: string }) {
  const repositories = useRepositories();
  const { data, error, loading } = useLoad(async () => {
    const detail = await repositories.product.get({ id: productId });
    const brandId = detail.product?.brandId;
    // 필수 고지는 브랜드에 있다. 브랜드를 못 읽어도 만들기는 막지 않는다 (고지 없이 진행)
    const notices = brandId ? await repositories.brand.get({ id: brandId }).then(b => noticesOf(b.brand), () => []) : [];
    // 상세페이지 구성 선택지(이름·설명)는 서버가 보낸다. 못 읽으면 고르기를 숨기고 추천 구성으로 만든다
    const categories = await repositories.page.categories().catch((): PageCategoryOption[] => []);
    return { detail, notices, categories };
  }, [productId]);

  if (loading && !data) return <Spinner />;
  if (error) return <ErrorText error={error} />;
  const { detail, notices, categories } = data!;
  const all = readFacts(detail.facts);
  const facts = confirmedFacts(all);
  if (facts.length === 0) {
    return (
      <Empty>
        <p className="font-semibold text-ink">‘{detail.product?.name}’에는 확정된 사실이 없어요</p>
        <p className="mt-1">저장소에서 사실을 먼저 넣어 주세요. 글에는 확정된 사실만 들어가요.</p>
        <LinkButton href={`/products/${productId}?tab=facts`} className="mt-5">저장소로 가기</LinkButton>
      </Empty>
    );
  }
  return <Compose productId={productId} name={detail.product?.name ?? "제품"} price={detail.product?.price} facts={facts} pending={groupFacts(all).pending.length} notices={notices} category={detail.detailCategory} categories={categories} />;
}

function Compose({ productId, name, price, facts, pending, notices, category, categories }: { productId: string; name: string; price?: string | null; facts: StoreFact[]; pending: number; notices: string[]; category?: Category; categories: PageCategoryOption[] }) {
  const repositories = useRepositories();
  const router = useRouter();
  const codes = facts.map(f => f.code);
  // 저장소·브랜드 설정을 다녀오거나 요청이 실패해 돌아와도 적던 내용이 남게, 이 탭에 기억해 둔다
  const keepKey = `compose.${productId}`;
  const { browser } = repositories;
  const [c, setC] = useState<Composition>(() => restoreComposition(browser.kept(keepKey), codes, notices, category) ?? startComposition(codes, notices, category));
  const kept = keepComposition(c, codes, notices);
  useEffect(() => {
    browser.keep(keepKey, kept);
  }, [browser, keepKey, kept]);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<unknown>(null);
  const set = (patch: Partial<Composition>) => setC(prev => ({ ...prev, ...patch }));
  // 결과물 하나에 1번씩 쓴다. 남은 횟수보다 많이 고르면 만들기를 막는다 (서버도 다시 확인한다)
  const credits = useCredits();
  const summary = compositionSummary(c);
  const problem = composeProblem(c) ?? creditsProblem(credits.data, summary.outputs);
  const onlyAd = wantsAd(c.outputs) && pageOutputs(c.outputs).length === 0;

  async function make() {
    if (problem || busy) return;
    if (onlyAd) {
      router.push(adHref(productId, c.factCodes));
      return;
    }
    setBusy(true);
    setError(null);
    const requests = pageRequests(c, codes);
    const made = await Promise.allSettled(requests.map(body => repositories.page.create({ productId }, body)));
    const ids = made.flatMap(r => (r.status === "fulfilled" && r.value?.id ? [r.value.id] : []));
    const failed = made.flatMap((r, i): PageOutput[] => (r.status === "rejected" ? [requests[i].kind] : []));
    if (ids.length === 0) {
      // 하나도 요청하지 못했으면 이 화면에 남아 이유를 보인다
      setError(made.find(r => r.status === "rejected")?.reason ?? new Error("만들기를 요청하지 못했어요"));
      setBusy(false);
      void credits.reload();
      return;
    }
    // 다 요청했으면 다음에는 처음 상태로 시작한다. 일부가 실패했으면 돌아와 다시 요청할 수 있게 둔다
    if (failed.length === 0) browser.keep(keepKey, null);
    router.push(resultHref({ productId, ids, ad: wantsAd(c.outputs), failed, facts: c.factCodes }));
  }

  return (
    <div className="xl:grid xl:grid-cols-[minmax(0,1fr)_20rem] xl:items-start xl:gap-10">
      <div className="min-w-0 space-y-10">
        <Section title="만들 결과물" sub="여러 개를 함께 고를 수 있어요">
          <div className="grid gap-3 sm:grid-cols-3">
            {OUTPUTS.map(o => {
              const on = c.outputs.includes(o.kind);
              return (
                <label key={o.kind} className={cx("flex cursor-pointer items-start gap-3 rounded-xl border p-4 transition-colors", on ? "border-accent bg-tint" : "border-line hover:border-accent")}>
                  <input type="checkbox" className="mt-0.5" checked={on} onChange={() => set({ outputs: toggle(c.outputs, o.kind, OUTPUTS.map(x => x.kind)) })} />
                  <span className="min-w-0">
                    <span className={cx("block font-bold", on && "text-accent-strong")}>{o.label}</span>
                    <span className="mt-0.5 block text-sm text-muted">{o.hint}</span>
                  </span>
                </label>
              );
            })}
          </div>
        </Section>

        {wantsDetail(c.outputs) && categories.length > 0 && (
          <Section title="상세페이지 구성" sub="업종에 맞는 구역과 순서로 만들어요. 사이즈 표·전성분·원재료·영양정보는 확정 사실이나 상세 정보가 있을 때만 들어가요">
            <div className="grid gap-3 sm:grid-cols-2">
              {categories.map(o => {
                const on = selectedCategory(c, o.kind);
                return (
                  <label key={o.kind} className={cx("flex cursor-pointer items-start gap-3 rounded-xl border p-4 transition-colors", on ? "border-accent bg-tint" : "border-line hover:border-accent")}>
                    <input type="radio" name="detail-category" className="mt-0.5" checked={on} onChange={() => set({ category: o.kind })} />
                    <span className="min-w-0">
                      <span className={cx("block font-bold", on && "text-accent-strong")}>{o.label}</span>
                      <span className="mt-0.5 block text-sm text-muted">{o.hint}</span>
                    </span>
                  </label>
                );
              })}
            </div>
          </Section>
        )}

        <Section title="넣을 사실" sub={`‘${name}’의 확정된 사실 ${facts.length}개 중 ${c.factCodes.length}개를 넣어요`}
          action={
            <div className="flex gap-1">
              <Button size="sm" variant="ghost" disabled={c.factCodes.length === codes.length} onClick={() => set({ factCodes: codes })}>전체 선택</Button>
              <Button size="sm" variant="ghost" disabled={c.factCodes.length === 0} onClick={() => set({ factCodes: [] })}>전체 해제</Button>
            </div>
          }>
          <ul className="divide-y divide-line rounded-xl border border-line">
            {facts.map(fact => {
              const inputId = `make-fact-${fact.id}`;
              return (
                <li key={fact.id} className="flex items-start gap-3 p-3 sm:p-4">
                  <input id={inputId} type="checkbox" className="mt-0.5" checked={c.factCodes.includes(fact.code)} onChange={() => set({ factCodes: toggle(c.factCodes, fact.code, codes) })} />
                  <div className="min-w-0 flex-1">
                    <label htmlFor={inputId} className="block cursor-pointer text-[15px] font-medium break-words">{fact.content}</label>
                    <FactSource fact={fact} />
                  </div>
                </li>
              );
            })}
          </ul>
          {pending > 0 && (
            <p className="mt-3 text-sm text-muted">
              확정 대기 중인 사실 {pending}개는 여기에 나오지 않아요.{" "}
              <Link href={`/products/${productId}?tab=facts`} className="font-semibold text-accent hover:underline">저장소에서 확인하기</Link>
            </p>
          )}
        </Section>

        <Section title="필수 고지" sub="체크한 문장을 글 끝에 그대로 붙여요">
          {notices.length === 0 ? (
            <p className="text-sm text-muted">
              브랜드 설정에 넣어 둔 필수 고지가 없어요.{" "}
              <Link href="/shop" className="font-semibold text-accent hover:underline">브랜드 설정에서 넣기</Link>
            </p>
          ) : (
            <ul className="space-y-1">
              {notices.map(notice => (
                <li key={notice}>
                  <label className="flex min-h-10 cursor-pointer items-center gap-3 text-[15px]">
                    <input type="checkbox" checked={c.notices.includes(notice)} onChange={() => set({ notices: toggle(c.notices, notice, notices) })} />
                    <span className="min-w-0 break-words">{notice}</span>
                  </label>
                </li>
              ))}
            </ul>
          )}
        </Section>

        <Section title="그 밖에">
          <div className="space-y-5">
            <Field label="꼭 넣을 내용 (선택)" hint="사실 목록에 있는 내용이어야 글에 들어가요">
              <Textarea maxLength={500} className="min-h-24" placeholder="예: 3월 말까지 무료 배송" value={c.mustInclude} onChange={e => set({ mustInclude: e.target.value })} />
            </Field>
            <label className="flex min-h-10 cursor-pointer items-center gap-3 text-[15px]">
              <input type="checkbox" checked={c.includePrice} onChange={e => set({ includePrice: e.target.checked })} />
              <span>가격 넣기 <span className="text-muted">{price ? `(${displayPrice(price)})` : "(기본 정보에 가격이 없으면 들어가지 않아요)"}</span></span>
            </label>
            <Field label="말투 메모 (선택)" hint="비워 두면 브랜드 설정의 말투를 써요">
              <Input maxLength={200} placeholder="예: 친구에게 말하듯 편하게" value={c.tone} onChange={e => set({ tone: e.target.value })} />
            </Field>
          </div>
        </Section>
      </div>

      <aside aria-label="요약" className="mt-10 rounded-2xl border border-line bg-wash p-5 xl:sticky xl:top-6 xl:mt-0">
        <h2 className="text-[15px] font-bold">{name}</h2>
        <dl className="mt-3 space-y-2 text-[15px]">
          <div className="flex justify-between gap-3"><dt className="text-muted">고른 사실</dt><dd className="font-bold">{summary.facts}개</dd></div>
          <div className="flex justify-between gap-3"><dt className="text-muted">결과물</dt><dd className="font-bold">{summary.outputs}개</dd></div>
          <div className="flex justify-between gap-3"><dt className="text-muted">필수 고지</dt><dd className="font-bold">{summary.notices}개</dd></div>
          {credits.data && (
            <div className="flex justify-between gap-3" title={creditsHint}><dt className="text-muted">이번 달 남은 횟수</dt><dd className="font-bold">{remainingCredits(credits.data)}번</dd></div>
          )}
        </dl>
        <p className="mt-2 text-xs text-muted">{creditsHint}</p>
        {summary.labels.length > 0 && <p className="mt-3 border-t border-line pt-3 text-sm text-muted">{summary.labels.join(", ")}</p>}
        <Button className="mt-5 w-full" busy={busy} disabled={problem !== null} onClick={() => void make()}>{onlyAd ? "인스타 광고 만들러 가기" : "만들기"}</Button>
        {problem && <p className="mt-2 text-sm text-muted">{problem}</p>}
        {error != null && <div className="mt-3"><ErrorText error={error} /></div>}
      </aside>
    </div>
  );
}

function Section({ title, sub, action, children }: { title: string; sub?: string; action?: React.ReactNode; children: React.ReactNode }) {
  return (
    <section>
      <div className="mb-3 flex flex-wrap items-end justify-between gap-x-3 gap-y-1">
        <div className="min-w-0">
          <h2 className="text-lg font-bold">{title}</h2>
          {sub && <p className="mt-0.5 text-sm text-muted">{sub}</p>}
        </div>
        {action}
      </div>
      {children}
    </section>
  );
}
