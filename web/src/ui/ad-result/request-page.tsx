"use client";

import { DeleteButton, adDeleteMessage } from "@/ui/shared/delete-button";
import { useRepositories } from "@/application/repositories";
import { useParams, useRouter } from "next/navigation";
import { useRequestProgress } from "@/application/request/use-request-progress";
import { BriefQuestions, BriefSummary } from "@/ui/ad-result/brief-questions";
import { Preview } from "@/ui/ad-result/preview";
import { Progress } from "@/ui/ad-result/progress";
import { Button, Card, Chip, ErrorText, PageTitle, Spinner } from "@/ui/shared";
import { STATUS } from "@/domain/shared/labels";

export default function RequestPage() {
  const repositories = useRepositories();
  const router = useRouter();
  const { id } = useParams<{ id: string }>();
  const { request, error, reload, setData, working } = useRequestProgress(id);

  if (!request) return error ? <ErrorText error={error} /> : <Spinner />;
  const r = request;
  const status = r.status ?? "NEEDS_INPUT";

  return (
    <>
      <PageTitle
        title={r.productName ?? "광고"}
        sub={r.rawText ? `“${r.rawText}”` : undefined}
        action={
          <Chip tone={status === "DONE" ? "ok" : status === "FAILED" ? "bad" : status === "NEEDS_INPUT" ? "warn" : "accent"}>
            {STATUS[status]}
            {r.content && ` · v${r.content.version}`}
          </Chip>
        }
      />
      {error && <ErrorText error={error} />}
      {status === "NEEDS_INPUT" && <BriefQuestions request={r} onUpdated={setData} />}
      {working && (
        <div className="space-y-5">
          <Progress status={status} stage={r.stage} />
          {r.brief && <BriefSummary brief={r.brief} productName={r.productName} evidenceText={r.evidenceText} />}
        </div>
      )}
      {status === "FAILED" && (
        <Card className="mb-5 border-bad/30">
          <p className="font-bold text-bad">만들지 못했어요</p>
          <p className="mt-1 text-sm text-muted">{r.error}</p>
          <Button
            className="mt-4"
            onClick={async () => {
              await repositories.request.regenerate({ id });
              void reload();
            }}
          >
            다시 만들기
          </Button>
        </Card>
      )}
      {r.content && !working && status !== "NEEDS_INPUT" && <Preview request={r} onChanged={reload} />}
      <div className="mt-6"><DeleteButton label="광고 삭제" message={adDeleteMessage}
        onDelete={() => repositories.request.remove({ id })}
        onDeleted={() => { router.replace("/home"); router.refresh(); }} /></div>
    </>
  );
}
