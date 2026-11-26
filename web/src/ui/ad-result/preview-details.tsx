import { Chip, cx } from "@/ui/shared";
import { noticeGroups, noticePlace } from "@/domain/shared/notices";
import type { ContentView } from "@/application/shared/types";

export function PhotoSummary({ content, omitted = [], byOrder = false }: { content: ContentView; omitted?: string[]; byOrder?: boolean }) {
  const p = content.photos;
  if (!p) return null;
  const excluded = p.excluded ?? [];
  return (
    <div className="rounded-2xl border border-line bg-surface p-4 text-sm">
      <p className="font-semibold">
        {p.used === 0
          ? excluded.length === 0 ? "사진이 없어 글 카드로 만들었어요" : "사진을 넣지 않아 글 카드로 만들었어요"
          : p.byAi ? `AI가 사진을 보고 ${p.used}장을 골랐어요` : byOrder ? `사진 순서대로 ${p.used}장을 넣었어요` : `사진 자동 분류대로 ${p.used}장을 넣었어요`}
      </p>
      {excluded.length > 0 && (
        <ul className="mt-2 space-y-1 text-muted">
          {excluded.map((e) => (
            <li key={e.photoId}>
              뺀 사진 {e.name ? `'${e.name}'` : ""}: {e.reason}
            </li>
          ))}
        </ul>
      )}
      {p.used !== 0 && !p.byAi && !byOrder && <p className="mt-1 text-muted">AI가 사진을 확인하지 못해 자동 분류대로 넣었어요. 표지는 맨 앞 사진이에요.</p>}
      {omitted.length > 0 && (
        <div className="mt-2 text-muted">
          <p className="font-semibold text-ink">빠진 카드</p>
          <ul className="mt-1 space-y-1">{omitted.map(reason => <li key={reason}>{reason}</li>)}</ul>
        </div>
      )}
    </div>
  );
}

/** 자동 검사를 끝까지 통과하지 못해 서버가 정리한 곳: 확인이 필요한 곳·뺀 카드·자동으로 고친 곳 */
export function CopyNotices({ content }: { content: ContentView }) {
  const groups = noticeGroups(content.notices);
  if (groups.length === 0) return null;
  const check = groups.some((g) => g.kind === "CHECK");
  return (
    <div className={cx("rounded-2xl border p-4 text-sm", check ? "border-warn/40 bg-warn/5" : "border-line bg-surface")}>
      <p className="font-semibold">AI가 검사를 끝까지 통과하지 못한 곳을 자동으로 정리했어요</p>
      {check && <p className="mt-1 text-muted">게시하기 전에 &apos;확인이 필요한 곳&apos;을 보고, 필요하면 문장 고치기로 바꿔 주세요. 이 결과는 자동 게시하지 않아요.</p>}
      {groups.map((g) => (
        <div key={g.kind} className="mt-3">
          <p className="font-semibold">
            <Chip tone={g.kind === "CHECK" ? "warn" : "ok"}>{g.title}</Chip>
          </p>
          <ul className="mt-1.5 space-y-1.5">
            {g.items.map((n, i) => (
              <li key={i} className="rounded-xl bg-background p-2.5">
                {noticePlace(n) && <span className="mr-2 text-xs text-muted">{noticePlace(n)}</span>}
                <span>{n.message}</span>
                {n.text && <p className="mt-1 text-muted">{n.text}</p>}
              </li>
            ))}
          </ul>
        </div>
      ))}
    </div>
  );
}

const SLOT_LABEL: Record<string, string> = { title: "제목", subtitle: "부제", body: "본문" };

/** 검수 지적 위치: "3번 카드 본문", "캡션", "해시태그" */
function where(p: { card?: number; slot?: string | null }) {
  if (p.card) return `${p.card}번 카드${p.slot ? ` ${SLOT_LABEL[p.slot] ?? p.slot}` : ""}`;
  return p.slot === "hashtags" ? "해시태그" : "캡션";
}

export function ReviewSummary({ content }: { content: ContentView }) {
  const rounds = content.reviews ?? [];
  const last = rounds.at(-1);
  // 문장 고치기에서 AI 검수 지적을 보고도 저장한 버전. 처음 만들 때 남은 지적은 서버가 표현을 빼거나 바꾼 것이다
  const accepted = last != null && !last.passed;
  const generated = content.origin === "GENERATE";
  const fixed = (accepted ? rounds.slice(0, -1) : rounds).filter((r) => !r.passed).flatMap((r) => r.issues ?? []);
  return (
    <details className="group rounded-2xl border border-line bg-surface p-4">
      <summary className="flex cursor-pointer list-none items-center gap-2">
        <span className="font-bold">법규 검수</span>
        {accepted ? <Chip tone="warn">{generated ? "확인 필요" : "확인 후 저장"}</Chip> : <Chip tone="ok">통과</Chip>}
        {fixed.length > 0 && <span className="text-sm text-muted">고친 문장 {fixed.length}개</span>}
        <span className="ml-auto text-sm text-muted group-open:hidden">자세히</span>
      </summary>
      <div className="mt-3">
      {accepted && (
        <div className="mb-3">
          <p className="mb-2 text-sm text-muted">
            {generated
              ? "마지막 검수에서도 지적된 내용이에요. 걸린 표현은 빼거나 바꿨으니 게시 전에 확인해 주세요."
              : "직접 고친 문장에 AI 검수가 지적한 내용이에요. 확인하고 저장했어요."}
          </p>
          <ul className="space-y-2 text-sm">
            {(last.issues ?? []).map((p, i) => (
              <li key={i} className="rounded-xl bg-background p-3">
                <Chip tone="warn">{p.rule}</Chip>
                <span className="ml-2 text-xs text-muted">{where(p)}</span>
                {p.text && <p className="mt-1.5 text-muted">{p.text}</p>}
                <p className="mt-1">{p.reason}</p>
              </li>
            ))}
          </ul>
        </div>
      )}
      {accepted ? null : fixed.length === 0 ? (
        <p className="text-sm text-muted">처음 쓴 카피가 바로 통과했어요.</p>
      ) : (
        <>
          <p className="mb-3 text-sm text-muted">검수에서 걸린 문장을 고쳐서 다시 썼어요.</p>
          <ul className="space-y-2 text-sm">
            {fixed.map((p, i) => (
              <li key={i} className="rounded-xl bg-background p-3">
                <Chip tone="bad">{p.rule}</Chip>
                <span className="ml-2 text-xs text-muted">{where(p)}</span>
                {p.text && <p className="mt-1.5 text-muted line-through">{p.text}</p>}
                <p className="mt-1">{p.reason}</p>
              </li>
            ))}
          </ul>
        </>
      )}
      <p className="mt-4 text-xs text-muted">
        검수는 실수를 줄이는 도구이지 법률 자문이 아니에요. 최종 게시 책임은 사용자에게 있어요.
        {content.durationMs != null && ` · 제작 ${Math.round(content.durationMs / 1000)}초`}
        {content.costUsd != null && ` · AI 비용 $${content.costUsd.toFixed(4)}`}
      </p>
      </div>
    </details>
  );
}

