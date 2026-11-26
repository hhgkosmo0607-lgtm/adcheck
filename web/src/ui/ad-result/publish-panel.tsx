"use client";

import { usePublish } from "@/application/content/use-publish";
import Link from "next/link";
import { Button, Card, Chip, ErrorText, Spinner } from "@/ui/shared";
import { useConfirm } from "@/ui/shared/confirm";
import type { ContentView } from "@/application/shared/types";

/**
 * 게시. 올라갈 계정의 이름과 프로필 사진을 크게 보여주고 확인받는다.
 * 계정 짝·연결 상태·일반 지식 확인은 서버가 다시 확인한다.
 */
export function PublishPanel({ brandId, content }: { brandId: string; content: ContentView }) {
  const ask = useConfirm();
  const { account, posts, busy, error, pending, deferred, published, publish } = usePublish(brandId, content);

  if (account.loading) return <Spinner small />;
  const acc = account.data;

  return (
    <Card>
      <h2 className="mb-4 text-lg font-bold">인스타 게시</h2>
      {!acc ? (
        <p className="text-sm text-muted">
          연결된 인스타 계정이 없어요.{" "}
          <Link href={`/brands/${brandId}`} className="font-semibold text-accent">
            브랜드 화면에서 연결하기 →
          </Link>
        </p>
      ) : (
        <div className="space-y-4">
          <div className="flex items-center gap-4 rounded-2xl bg-background p-4">
            {acc.profilePictureUrl ? (
              // eslint-disable-next-line @next/next/no-img-element -- 인스타 프로필 사진
              <img src={acc.profilePictureUrl} alt="" className="h-16 w-16 rounded-full object-cover" />
            ) : (
              <span className="h-16 w-16 rounded-full bg-line" />
            )}
            <div>
              <p className="text-xs text-muted">이 계정에 올라갑니다</p>
              <p className="text-xl font-extrabold">@{acc.username}</p>
              {acc.nature === "PROMOTION" && <Chip tone="warn">홍보·협찬 · 캡션에 광고 표시</Chip>}
            </div>
          </div>
          {!acc.canPublish && (
            <p className="text-sm text-bad">
              연결이 만료되었어요.{" "}
              <Link href={`/brands/${brandId}`} className="font-semibold underline">
                다시 연결하기
              </Link>
            </p>
          )}
          {!content.knowledgeConfirmed && <p className="text-sm text-warn">위의 &apos;일반 지식&apos; 문장을 먼저 확인해주세요.</p>}
          {published ? (
            <p className="text-sm text-ok">
              게시했어요.{" "}
              {published.permalink && (
                <a href={published.permalink} target="_blank" rel="noreferrer" className="font-semibold underline">
                  인스타에서 보기
                </a>
              )}
            </p>
          ) : (
            <Button
              busy={busy || pending}
              disabled={!acc.canPublish || !content.knowledgeConfirmed}
              onClick={async () => {
                const ok = await ask({
                  title: `@${acc.username}에 지금 게시할까요?`,
                  message: "인스타그램에 바로 공개 게시물로 올라가요.",
                  confirmLabel: "게시하기",
                });
                if (!ok) return;
                await publish(acc);
              }}
            >
              {deferred ? "자동 게시 대기 중" : pending ? "게시하는 중" : "지금 게시"}
            </Button>
          )}
          {deferred && (
            <p className="text-sm text-warn">
              {deferred.error} (
              {new Date(deferred.scheduledAt!).toLocaleString("ko-KR", { dateStyle: "short", timeStyle: "short" })}에 다시
              시도)
            </p>
          )}
          {posts.data
            ?.filter((p) => p.status === "FAILED")
            .slice(0, 1)
            .map((p) => (
              <p key={p.id} className="text-sm text-bad">
                게시 실패: {p.error}
              </p>
            ))}
          <ErrorText error={error} />
        </div>
      )}
    </Card>
  );
}
