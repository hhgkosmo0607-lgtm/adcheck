"use client";

import { useParams, useRouter } from "next/navigation";
import { useState } from "react";
import { useRepositories } from "@/application/repositories";
import { usePageProgress } from "@/application/page/use-page-progress";
import { isDone, isFailed, kindLabel, statusLabel, statusTone } from "@/domain/page/page";
import { categoryLabel } from "@/domain/page/sections";
import { Button, Card, Chip, ErrorText, LinkButton, PageTitle, Spinner } from "@/ui/shared";
import { DeleteButton } from "@/ui/shared/delete-button";
import { PageProgress } from "./page-progress";
import { PageResult } from "./page-result";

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
        sub={[kindLabel(page.kind), categoryLabel(page)].filter(Boolean).join(" · ")}
        action={!isDone(page.status) && <Chip tone={statusTone(page.status)}>{statusLabel(page.status)}</Chip>}
      />
      {error != null && <div className="mb-5"><ErrorText error={error} /></div>}
      {working && <PageProgress page={page} />}
      {isFailed(page.status) && (
        <Card className="mb-5 max-w-xl border-bad/30">
          <p className="font-bold text-bad">만들지 못했어요</p>
          <p className="mt-1 text-sm text-muted">{page.error || "잠시 뒤 다시 만들어 주세요."}</p>
          <Button className="mt-4" busy={retrying} onClick={() => void retry()}>다시 만들기</Button>
          {retryError != null && <div className="mt-3"><ErrorText error={retryError} /></div>}
        </Card>
      )}
      {isDone(page.status) && <PageResult page={page} onChanged={setData} />}
      <div className="mt-8 flex flex-wrap items-start justify-between gap-3 border-t border-line pt-6">
        <LinkButton variant="secondary" href={`/products/${page.productId}`}>← 제품으로 돌아가기</LinkButton>
        <DeleteButton label={`${kindLabel(page.kind)} 삭제`} message={pageDeleteMessage}
          onDelete={() => repositories.page.remove({ id })}
          onDeleted={() => { router.replace(`/products/${page.productId}`); router.refresh(); }} />
      </div>
    </>
  );
}
