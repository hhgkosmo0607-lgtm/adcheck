"use client";

import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import { Suspense, useState } from "react";
import { useRepositories } from "@/application/repositories";
import { useMadePages, type MadeEntry } from "@/application/page/use-made-pages";
import { adHref, makeHref, outputLabel, readResult, removeId, replaceId, resultHref } from "@/domain/make/make";
import { isDone, isFailed, isWorking, kindLabel, statusLabel, statusTone, summaryCheck } from "@/domain/page/page";
import { canExport } from "@/domain/page/review";
import type { PageView } from "@/domain/page/types";
import { Button, Card, Chip, cx, Empty, ErrorText, LinkButton, PageTitle, Spinner } from "@/ui/shared";
import { DeleteButton } from "@/ui/shared/delete-button";
import { MakeSteps } from "@/ui/shared/make-steps";
import { TabPanel, Tabs, type TabItem } from "@/ui/shared/tabs";
import { PageProgress } from "./page-progress";
import { PageResult } from "./page-result";

const GROUP = "made";
const FAILED = "failed-";
const pageDeleteMessage = "이 글과 검수 결과, 만든 이미지를 지워요. 되돌릴 수 없어요.";

/**
 * `/make/result?product=…&ids=a,b` 만들기 3단계: 만든 블로그 글·상세페이지를 탭으로 나란히.
 * 탭마다 진행 → 본문·검수표·내보내기. 만든 글의 id를 주소에 담아 새로 고쳐도 같은 탭이 보인다.
 * 인스타 광고를 골랐으면 탭 대신 기존 광고 제작 흐름으로 가는 카드를 보인다.
 */
export default function MakeResultPage() {
  return (
    <Suspense fallback={<Spinner />}>
      <MakeResult />
    </Suspense>
  );
}

function MakeResult() {
  const params = useSearchParams();
  const router = useRouter();
  const result = readResult(name => params.get(name));
  const { entries, reload, setPage } = useMadePages(result.ids);
  const [picked, setPicked] = useState<string | null>(null);

  const tabs: TabItem[] = [
    ...result.ids.map(id => ({ id, label: tabLabel(entries[id]), badge: tabBadge(entries[id]) })),
    ...result.failed.map(kind => ({ id: `${FAILED}${kind}`, label: outputLabel(kind), badge: <Chip tone="bad">요청 실패</Chip> })),
  ];
  const active = tabs.find(t => t.id === picked)?.id ?? tabs[0]?.id ?? null;
  const go = (next: typeof result) => router.replace(resultHref(next), { scroll: false });

  return (
    <>
      <PageTitle title="만들기" sub="검수를 통과한 결과물만 내보낼 수 있어요. 걸린 곳은 바로 고칠 수 있어요" />
      <MakeSteps current={3} productId={result.productId} />
      <div className="space-y-6">
        {result.ad && result.productId && (
          <Card className="flex flex-wrap items-center justify-between gap-x-4 gap-y-3 bg-wash">
            <div className="min-w-0">
              <h2 className="font-bold">인스타 광고</h2>
              <p className="mt-0.5 text-sm text-muted">사진과 카드 구성을 골라 따로 만들어요. 이 제품이 선택된 채로 열려요.</p>
            </div>
            <LinkButton href={adHref(result.productId, result.facts)} variant={tabs.length === 0 ? "primary" : "secondary"}>인스타 광고 만들러 가기</LinkButton>
          </Card>
        )}
        {tabs.length === 0 && !result.ad && (
          <Empty>
            <p className="font-semibold text-ink">보여 줄 결과물이 없어요</p>
            <p className="mt-1">제품과 내용을 고르면 여기에 결과물이 나와요.</p>
            <LinkButton href={makeHref(result.productId)} className="mt-5">만들기로 돌아가기</LinkButton>
          </Empty>
        )}
        {active && (
          <div>
            <Tabs group={GROUP} label="결과물" tabs={tabs} active={active} onChange={setPicked} />
            <TabPanel group={GROUP} id={active} className="pt-6">
              {active.startsWith(FAILED) ? (
                <Card className="max-w-xl border-bad/30">
                  <p className="font-bold text-bad">{outputLabel(active.slice(FAILED.length))} 만들기를 요청하지 못했어요</p>
                  <p className="mt-1 text-sm text-muted">내용 구성으로 돌아가 다시 만들어 주세요. 이미 만든 다른 결과물은 그대로 있어요.</p>
                  <LinkButton href={makeHref(result.productId)} variant="secondary" className="mt-4">내용 구성으로 돌아가기</LinkButton>
                </Card>
              ) : (
                <MadePanel key={active} id={active} entry={entries[active]} reload={() => reload(active)} onChanged={page => setPage(active, page)}
                  onReplaced={next => { setPicked(next); go(replaceId(result, active, next)); }}
                  onDeleted={() => { setPicked(null); go(removeId(result, active)); }} />
              )}
            </TabPanel>
          </div>
        )}
      </div>
    </>
  );
}

function tabLabel(entry: MadeEntry | undefined): string {
  return entry?.page ? kindLabel(entry.page.kind) : entry?.error ? "불러오지 못함" : "불러오는 중";
}
function tabBadge(entry: MadeEntry | undefined) {
  const page = entry?.page;
  if (!page) return undefined;
  const check = summaryCheck({ status: page.status, passed: canExport(page) });
  return check ? <Chip tone={check.tone}>{check.label}</Chip> : <Chip tone={statusTone(page.status)}>{statusLabel(page.status)}</Chip>;
}

/** 탭 하나의 내용: 진행 → (실패하면 다시 만들기) → 본문·검수표·내보내기 */
function MadePanel({ id, entry, reload, onChanged, onReplaced, onDeleted }: {
  id: string; entry: MadeEntry | undefined; reload: () => Promise<void>;
  onChanged: (page: PageView) => void; onReplaced: (id: string) => void; onDeleted: () => void;
}) {
  const repositories = useRepositories();
  const [retrying, setRetrying] = useState(false);
  const [retryError, setRetryError] = useState<unknown>(null);
  const page = entry?.page;
  if (!page) return entry?.error ? <ErrorText error={entry.error} /> : <Spinner />;

  async function retry() {
    setRetrying(true);
    setRetryError(null);
    try {
      const next = await repositories.page.retry({ id });
      // 서버가 새 번호로 다시 만들면 같은 탭 자리의 id를 바꾼다
      if (next?.id && next.id !== id) onReplaced(next.id);
      else await reload();
    } catch (e) {
      setRetryError(e);
    } finally {
      setRetrying(false);
    }
  }

  return (
    <div>
      {/* 제목은 본문 맨 위에 있으므로 여기서는 반복하지 않는다 (만드는 중·실패일 때만 보인다) */}
      <div className="mb-4 flex flex-wrap items-baseline justify-between gap-x-4 gap-y-1">
        <h2 className={cx("min-w-0 text-xl font-bold break-words", isDone(page.status) && "sr-only")}>{page.title || kindLabel(page.kind)}</h2>
        <Link href={`/pages/${id}`} className="ml-auto flex min-h-9 shrink-0 items-center text-sm font-semibold text-accent hover:text-accent-strong hover:underline">이 글만 따로 열기</Link>
      </div>
      {entry.error != null && <div className="mb-5"><ErrorText error={entry.error} /></div>}
      {isWorking(page.status) && <PageProgress page={page} />}
      {isFailed(page.status) && (
        <Card className="max-w-xl border-bad/30">
          <p className="font-bold text-bad">만들지 못했어요</p>
          <p className="mt-1 text-sm text-muted">{page.error || "잠시 뒤 다시 만들어 주세요."}</p>
          <Button className="mt-4" busy={retrying} onClick={() => void retry()}>다시 만들기</Button>
          {retryError != null && <div className="mt-3"><ErrorText error={retryError} /></div>}
        </Card>
      )}
      {isDone(page.status) && <PageResult page={page} onChanged={onChanged} />}
      <div className="mt-8 flex justify-end border-t border-line pt-6">
        <DeleteButton label={`${kindLabel(page.kind)} 삭제`} message={pageDeleteMessage}
          onDelete={() => repositories.page.remove({ id })} onDeleted={onDeleted} />
      </div>
    </div>
  );
}
