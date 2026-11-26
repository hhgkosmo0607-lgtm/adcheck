"use client";

import type { CreateSummaryValue } from "@/domain/ad-create/summary";
import type { AdOptions } from "@/domain/ad-create/types";
import { isMixed } from "@/domain/ad-create/composition";
import { AD_EXAMPLES, exampleGenre } from "@/domain/ad-create/ad-example-data";
import { CREATIVE_EXAMPLE_COPY } from "@/domain/ad-create/creative-example-data";
import { AdExampleCards } from "./ad-example-cards";
import { CreativeExampleCard } from "./creative-example-card";
import { TEMPLATE } from "@/domain/shared/labels";
import { Button, cx, ErrorText } from "@/ui/shared";

export type CreateActionProps = {
  summary: CreateSummaryValue;
  error: unknown;
  making: boolean;
  autoPublishUsername?: string | null;
  onMake: () => void;
};

/** 넓은 화면 요약과 좁은 화면 막대가 같은 안내·동작을 사용한다. */
function CreateAction({ summary, error, making, autoPublishUsername, onMake }: CreateActionProps) {
  return <>
    <ErrorText error={error} />
    {summary.photoNotice && <p className="mb-2 text-center text-sm text-muted">사진이 없으면 글 카드만 나와요</p>}
    <Button className={cx("w-full whitespace-normal", !!error && "mt-2")} busy={making} disabled={summary.disabled} onClick={onMake}>
      {summary.label}
    </Button>
    <p className="mt-1.5 text-center text-xs text-muted">
      {autoPublishUsername ? `완성되면 @${autoPublishUsername}에 자동으로 올라가요` : "고른 구성과 배치로 만들어요. 다 되면 확인하고 올려요"}
    </p>
  </>;
}

export function CreateSummary(props: CreateActionProps & { genreLabel: string; layout?: AdOptions["textLayout"] }) {
  const { summary, genreLabel } = props;
  const kind = exampleGenre(summary.genre, summary.template);
  const rows = [
    ["브랜드", summary.brand], ["제품", summary.products],
    ...(summary.topic === null ? [] : [["주제", summary.topic]]),
    ["장르", genreLabel], ["구성", TEMPLATE[summary.template]],
    ["대상", summary.target], ["장수", summary.cards], ["말투 · 색", summary.look],
  ];
  return <>
    <aside aria-label="제작 요약" className="hidden min-w-0 lg:sticky lg:top-20 lg:block lg:self-start">
      <div className="space-y-5 rounded-2xl border border-line bg-surface p-5">
        <h2 className="text-lg font-bold">제작 요약</h2>
        <dl className="space-y-3 text-sm">
          {rows.map(([label, value]) => <div key={label}>
            <dt className="text-muted">{label}</dt>
            <dd className="mt-1 break-words font-medium">{value}</dd>
          </div>)}
        </dl>
        <div>
          <p className="mb-2 text-xs text-muted">구성 예시 · 실제 결과물 아님</p>
          {isMixed(summary.template) ? <div className="w-28">
            <CreativeExampleCard direction="PHOTO" series={AD_EXAMPLES[kind]} copy={CREATIVE_EXAMPLE_COPY[kind]} alt="혼합형 표지 가상 예시, 실제 결과물 아님" />
          </div> : <div style={{ zoom: 0.5 }}>
            <AdExampleCards genre={summary.genre} template={summary.template} layout={props.layout ?? "AUTO"} />
          </div>}
        </div>
        {summary.problem && <p className="text-sm text-muted">{summary.problem}</p>}
        <CreateAction {...props} />
      </div>
    </aside>
    <div className="fixed inset-x-0 bottom-0 z-10 border-t border-line bg-background/95 backdrop-blur lg:hidden">
      <div className="mx-auto max-w-2xl px-4 py-3"><CreateAction {...props} /></div>
    </div>
  </>;
}
