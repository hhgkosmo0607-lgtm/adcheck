"use client";

import { isWorking } from "@/domain/page/page";
import { useRepositories } from "../repositories";
import { useLoad } from "../shared/use-load";
import { usePoll } from "../shared/use-poll";

/** 결과물을 읽고, 만드는 중이면 조회가 끝난 2초 뒤 다시 읽는다. 끝나거나 화면을 나가면 멈춘다. */
export function usePageProgress(id: string) {
  const repositories = useRepositories();
  const { data: page, error, loading, reload, setData } = useLoad(
    () => repositories.page.get({ id }),
    [id],
  );

  const working = isWorking(page?.status);
  usePoll(working ? id : "", reload);

  return { page, error, loading, reload, setData, working };
}
