"use client";

import { useParams, useRouter } from "next/navigation";
import { useState } from "react";
import { useRepositories } from "@/application/repositories";
import { usePageEditor } from "@/application/page/use-page-editor";
import { usePageProgress } from "@/application/page/use-page-progress";
import { isDone, isFailed, kindLabel, statusLabel, statusTone } from "@/domain/page/page";
import type { PageView } from "@/domain/page/types";
import { Button, Card, Chip, ErrorText, LinkButton, PageTitle, Spinner } from "@/ui/shared";
import { DeleteButton } from "@/ui/shared/delete-button";
import { PageBody } from "./page-body";
import { PageExport } from "./page-export";
import { PageProgress } from "./page-progress";
import { PageReport } from "./page-report";

const pageDeleteMessage = "이 글과 검수 결과, 만든 이미지를 지워요. 되돌릴 수 없어요.";

/** `/pages/{id}`: 블로그 글·상세페이지 결과. 진행 → 보기·고치기 → 검수 → 내보내기. */
export default function PageResultPage() {
  const repositories = useRepositories();
  const router = useRouter();
  const { id } = useParams<{ id: string }>();
  const { page, error, reload, setData, working } = usePageProgress(id);
  const [retrying, setRetrying] = useState(false);
  const [retryError, setRetryError] = useState<unknown>(null);

  if (!page) return error ? <ErrorText error={error} /> : <Spinner />;

  async function retry() {
    setRetrying(true);
    setRetryError(null);
    try {
      const next = await repositories.page.retry({ id });
      // 서버가 새 번호로 다시 만들면 그 화면으로 옮긴다
      if (next?.id && next.id !== id) router.replace(`/pages/${next.id}`);
      else await reload();
    } catch (e) {
      setRetryError(e);
    } finally {
      setRetrying(false);
    }
  }

  return (
    <>
      <PageTitle
        title={page.title || kindLabel(page.kind)}
        sub={kindLabel(page.kind)}
        action={<Chip tone={statusTone(page.status)}>{statusLabel(page.status)}</Chip>}
      />
      {error != null && <div className="mb-5"><ErrorText error={error} /></div>}
      {working && <PageProgress page={page} />}
      {isFailed(page.status) && (
        <Card className="mb-5 border-bad/30">
          <p className="font-bold text-bad">만들지 못했어요</p>
          <p className="mt-1 text-sm text-muted">{page.error || "잠시 뒤 다시 만들어 주세요."}</p>
          <Button className="mt-4" busy={retrying} onClick={() => void retry()}>다시 만들기</Button>
          {retryError != null && <div className="mt-3"><ErrorText error={retryError} /></div>}
        </Card>
      )}
      {isDone(page.status) && <PageResult page={page} onChanged={setData} />}
      <div className="mt-6 flex flex-wrap items-start justify-between gap-3">
        <LinkButton variant="secondary" href={`/products/${page.productId}`}>제품으로 돌아가기</LinkButton>
        <DeleteButton label={`${kindLabel(page.kind)} 삭제`} message={pageDeleteMessage}
          onDelete={() => repositories.page.remove({ id })}
          onDeleted={() => { router.replace(`/products/${page.productId}`); router.refresh(); }} />
      </div>
    </>
  );
}

function PageResult({ page, onChanged }: { page: PageView; onChanged: (page: PageView) => void }) {
  const editor = usePageEditor(page, onChanged);
  const [highlight, setHighlight] = useState<string | null>(null);
  const dropped = page.dropped ?? [];

  function show(target: string) {
    setHighlight(target);
    document.getElementById(target)?.scrollIntoView({ behavior: "smooth", block: "center" });
  }

  return (
    <div className="space-y-5">
      <PageExport page={page} />
      <PageBody page={page} highlight={highlight} actions={editor} />
      {editor.error != null && <ErrorText error={editor.error} />}
      <PageReport page={page} busy={editor.busy !== null} onShow={show} onFix={finding => void editor.applyFix(finding)} />
      {dropped.length > 0 && (
        <Card>
          <details>
            <summary className="cursor-pointer text-[15px] font-semibold">뺀 문장 {dropped.length}개와 이유</summary>
            <p className="mt-2 text-sm text-muted">자료에서 근거를 찾지 못해 글에 넣지 않은 문장이에요.</p>
            <ul className="mt-3 space-y-3">
              {dropped.map((d, i) => (
                <li key={i} className="rounded-xl border border-line p-3 text-sm">
                  <p className="text-muted line-through">{d.text}</p>
                  <p className="mt-1">이유: {d.reason}</p>
                </li>
              ))}
            </ul>
          </details>
        </Card>
      )}
    </div>
  );
}
