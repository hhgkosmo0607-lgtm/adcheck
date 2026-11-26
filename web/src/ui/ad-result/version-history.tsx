"use client";

import { useRepositories } from "@/application/repositories";
import { Chip, cx, ErrorText, Spinner } from "@/ui/shared";
import { useLoad } from "@/application/shared/use-load";
import { ORIGIN } from "@/domain/shared/labels";

/**
 * 버전 기록. 최신이 위. 누르면 그 버전을 왼쪽 미리보기에 띄운다.
 * @param latest 지금 최신 버전 번호 (바뀌면 목록을 다시 불러온다)
 * @param viewing 미리보기에 띄운 버전 (null이면 최신)
 */
export function VersionHistory({
  requestId,
  latest,
  viewing,
  onView,
}: {
  requestId: string;
  latest: number;
  viewing: number | null;
  onView: (version: number | null) => void;
}) {
  const repositories = useRepositories();
  const versions = useLoad(
    () => repositories.request.versions({ id: requestId }),
    [requestId, latest],
  );
  if (versions.loading) return <Spinner small />;
  if (versions.error) return <ErrorText error={versions.error} />;
  const shown = viewing ?? latest;

  return (
    <ol className="space-y-1.5">
      {(versions.data ?? []).map((v) => {
        const isLatest = v.version === latest;
        return (
          <li key={v.id}>
            <button
              type="button"
              onClick={() => onView(isLatest ? null : v.version!)}
              aria-current={v.version === shown ? "true" : undefined}
              className={cx(
                "flex w-full items-center gap-3 rounded-xl border p-2 text-left transition",
                v.version === shown ? "border-ink bg-background" : "border-transparent hover:border-line",
              )}
            >
              {v.thumbnailUrl ? (
                // eslint-disable-next-line @next/next/no-img-element -- 서명된 주소
                <img src={v.thumbnailUrl} alt="" className="h-12 w-10 shrink-0 rounded-md object-cover" />
              ) : (
                <span className="h-12 w-10 shrink-0 rounded-md bg-line/50" />
              )}
              <span className="min-w-0 flex-1">
                <span className="flex flex-wrap items-center gap-1.5 text-sm">
                  <span className="font-semibold">v{v.version}</span>
                  <Chip tone={v.origin === "GENERATE" ? "neutral" : "accent"}>{ORIGIN[v.origin ?? ""] ?? v.origin}</Chip>
                  {isLatest && <Chip tone="ok">지금 버전</Chip>}
                  {v.published && <Chip tone="ok">게시됨</Chip>}
                </span>
                <span className="mt-0.5 block truncate text-xs text-muted">
                  {v.note ? `${v.note} · ` : ""}
                  {v.createdAt ? new Date(v.createdAt).toLocaleString("ko-KR", { dateStyle: "short", timeStyle: "short" }) : ""}
                </span>
              </span>
            </button>
          </li>
        );
      })}
    </ol>
  );
}
