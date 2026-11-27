"use client";

import { useState } from "react";
import { useRepositories } from "@/application/repositories";
import { useLoad } from "@/application/shared/use-load";
import { useShop } from "@/application/shared/use-shop";
import { charCount, TEXT_MAX, tooLong, findingReason, fixGuide, highlight, markFound, orderedFindings, reviewInput, reviewSummary, severityLabel } from "@/domain/check/check";
import type { TextReview } from "@/domain/check/types";
import { Button, Card, Chip, cx, Empty, ErrorText, LinkButton, PageTitle, Spinner, Textarea } from "@/ui/shared";
import { ShopSwitcher } from "@/ui/shared/shop-switcher";

/**
 * `/check` 받은 글 검수: 체험단·외주가 써 온 글을 붙여 넣어 고른 제품의 확정 사실과 대조한다. 저장하지 않는다.
 * 제품 고르기 → 글 붙여 넣기 → 협찬 글 체크 → 검수 → 지적 목록·원문 강조·수정 안내 복사.
 */
export default function CheckPage() {
  const { shops, shopId, loading, error, choose } = useShop();
  return (
    <>
      <PageTitle title="받은 글 검수" sub="체험단이나 외주가 써 온 글을 붙여 넣으면, 저장소의 사실과 다른 곳을 찾아 줘요"
        action={<ShopSwitcher shops={shops} shopId={shopId} onChoose={choose} />} />
      {loading ? <Spinner /> : error ? <ErrorText error={error} /> : shopId ? <Check key={shopId} shopId={shopId} /> : null}
    </>
  );
}

function Check({ shopId }: { shopId: string }) {
  const repositories = useRepositories();
  const products = useLoad(() => repositories.product.list({ brandId: shopId }), [shopId]);
  const [picked, setPicked] = useState<string | null>(null);
  const [text, setText] = useState("");
  const [sponsored, setSponsored] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<unknown>(null);
  /** 검수한 때의 글과 결과. 글을 고쳐도 결과의 원문 강조는 검수한 글 기준으로 보인다 */
  const [result, setResult] = useState<{ text: string; productId: string; sponsored: boolean; productName: string; review: TextReview } | null>(null);

  if (products.loading && !products.data) return <Spinner />;
  if (products.error) return <ErrorText error={products.error} />;
  const list = products.data ?? [];
  if (list.length === 0) {
    return (
      <Empty>
        <p className="font-semibold text-ink">검수할 기준이 되는 제품이 없어요</p>
        <p className="mt-1">저장소에 제품과 사실을 넣으면, 받은 글을 그 사실과 대조할 수 있어요.</p>
        <LinkButton href="/store" className="mt-5">저장소에 제품 추가하기</LinkButton>
      </Empty>
    );
  }
  const productId = list.find(p => p.id === picked)?.id ?? list[0].id!;
  const product = list.find(p => p.id === productId)!;
  const input = reviewInput(text, sponsored);

  async function review(e: React.FormEvent) {
    e.preventDefault();
    if (!input || busy) return;
    setBusy(true);
    setError(null);
    try {
      const done = await repositories.product.reviewText({ id: productId }, input);
      setResult({ text: input.text, productId, sponsored, productName: product.name ?? "", review: done });
    } catch (err) {
      setError(err);
      setResult(null);
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="space-y-8">
      <form onSubmit={review} className="max-w-3xl space-y-5">
        <label className="block">
          <span className="mb-1.5 block text-sm font-semibold">어느 제품의 글인가요?</span>
          <select value={productId} onChange={e => setPicked(e.target.value)}
            className="min-h-11 w-full max-w-md rounded-lg border border-line bg-surface py-2 pr-8 pl-3.5 text-[15px] hover:border-muted/50">
            {list.map(p => <option key={p.id} value={p.id}>{p.name} (사실 {p.factCount ?? 0}개)</option>)}
          </select>
        </label>
        <label className="block">
          <span className="mb-1.5 flex items-baseline justify-between gap-3">
            <span className="text-sm font-semibold">받은 글</span>
            <span className={cx("text-xs", tooLong(text) ? "font-semibold text-bad" : "text-muted")} aria-live="polite">
              {charCount(text).toLocaleString("ko-KR")}자{tooLong(text) ? ` (${TEXT_MAX.toLocaleString("ko-KR")}자까지 검수할 수 있어요)` : ""}
            </span>
          </span>
          <Textarea className="min-h-64" placeholder="블로그 글이나 인스타 글을 그대로 붙여 넣으세요" value={text} onChange={e => setText(e.target.value)} />
        </label>
        <label className="flex cursor-pointer items-start gap-3 text-[15px]">
          <input type="checkbox" className="mt-0.5" checked={sponsored} onChange={e => setSponsored(e.target.checked)} />
          <span>
            협찬·체험단 글이에요
            <span className="block text-sm text-muted">“광고”, “협찬”, “제공받아” 같은 표시 문구가 있는지도 봐요</span>
          </span>
        </label>
        <ErrorText error={error} />
        <Button type="submit" busy={busy} disabled={!input}>검수하기</Button>
      </form>
      {result && <CheckResult text={result.text} productName={result.productName} review={result.review} stale={result.text !== text || result.productId !== productId || result.sponsored !== sponsored} />}
    </div>
  );
}

function CheckResult({ text, productName, review, stale }: { text: string; productName: string; review: TextReview; stale: boolean }) {
  const { browser } = useRepositories();
  const [copied, setCopied] = useState(false);
  const [copyError, setCopyError] = useState<unknown>(null);
  const summary = reviewSummary(review);
  const findings = orderedFindings(review);
  const guide = fixGuide(review, productName);
  const segments = highlight(text, findings);

  async function copy() {
    if (!guide) return;
    setCopyError(null);
    try {
      await browser.copyText(guide);
      setCopied(true);
    } catch (e) {
      setCopyError(e);
    }
  }

  return (
    <section aria-labelledby="check-result" className="border-t border-line pt-8">
      <div className="flex flex-wrap items-start justify-between gap-x-4 gap-y-3">
        <div className="min-w-0">
          <h2 id="check-result" className="flex flex-wrap items-center gap-2 text-xl font-bold">
            검수 결과 <Chip tone={summary.passed ? "ok" : "bad"}>{summary.passed ? "통과" : "실패"}</Chip>
          </h2>
          <p className={cx("mt-1 text-[15px] font-semibold", summary.passed ? "text-ok" : "text-bad")}>{summary.title}</p>
          <p className="text-sm text-muted">{summary.detail}</p>
        </div>
        {guide && (
          <div className="text-right">
            <Button variant="secondary" onClick={() => void copy()}>수정 안내 복사</Button>
            {copied && <p role="status" className="mt-1.5 text-sm text-ok">복사했어요. 글쓴이에게 붙여 보내세요</p>}
          </div>
        )}
      </div>
      {copyError != null && <div className="mt-3"><ErrorText error={copyError} /></div>}
      {stale && <p className="mt-4 rounded-lg bg-warn/10 px-3.5 py-2.5 text-sm text-warn">위의 글이나 제품, 협찬 표시를 바꿨어요. 아래 결과는 바꾸기 전 것이에요. 다시 검수해 주세요.</p>}

      <div className="mt-6 grid gap-6 xl:grid-cols-2 xl:items-start">
        {findings.length > 0 && (
          <ol className="space-y-3">
            {findings.map((finding, i) => {
              const severity = severityLabel(finding);
              return (
                <li key={i} className="rounded-xl border border-line p-4">
                  <div className="flex flex-wrap items-center gap-2">
                    <span className="flex h-6 min-w-6 items-center justify-center rounded-full bg-wash px-1.5 text-xs font-bold">{i + 1}</span>
                    <Chip tone={severity.tone}>{severity.label}</Chip>
                  </div>
                  <p className="mt-2 text-[15px] font-semibold">{findingReason(finding)}</p>
                  {finding.sentence ? (
                    <p className="mt-2 border-l-2 border-line pl-3 text-[15px] break-words">
                      {markFound(finding.sentence, finding.found).map((piece, j) =>
                        piece.hit ? <mark key={j} className={cx("rounded px-0.5 font-bold", severity.tone === "bad" ? "bg-bad/15 text-bad" : "bg-warn/15 text-warn")}>{piece.text}</mark> : <span key={j}>{piece.text}</span>)}
                    </p>
                  ) : (
                    <p className="mt-2 text-sm text-muted">글 전체에 해당해요</p>
                  )}
                  {finding.suggest && <p className="mt-2 text-sm">바꿀 값: <strong className="font-bold text-ok">{finding.suggest}</strong></p>}
                </li>
              );
            })}
          </ol>
        )}
        <Card className="min-w-0">
          <h3 className="mb-3 text-[15px] font-bold">검수한 글</h3>
          <p className="text-[15px] leading-7 break-words whitespace-pre-wrap">
            {segments.map((segment, i) => segment.finding === null ? <span key={i}>{segment.text}</span> : (
              <mark key={i} className={cx("rounded px-0.5 text-ink", segment.tone === "bad" ? "bg-bad/15" : "bg-warn/15")}>
                {segment.text}
                <sup className={cx("ml-0.5 font-bold", segment.tone === "bad" ? "text-bad" : "text-warn")}>{segment.finding + 1}</sup>
              </mark>
            ))}
          </p>
        </Card>
      </div>
    </section>
  );
}
