"use client";

import { useEffect } from "react";
import { isWorking } from "@/domain/page/page";
import { useRepositories } from "../repositories";
import { useLoad } from "../shared/use-load";

/** 결과물을 읽고, 만드는 중이면 조회가 끝난 2초 뒤 다시 읽는다. 끝나거나 화면을 나가면 멈춘다. */
export function usePageProgress(id: string) {
  const repositories = useRepositories();
  const { data: page, error, loading, reload, setData } = useLoad(
    () => repositories.page.get({ id }),
    [id],
  );

  const working = isWorking(page?.status);
  useEffect(() => {
    if (!working) return;
    let stopped = false;
    let timer: ReturnType<typeof setTimeout>;
    const poll = async () => {
      await reload();
      if (!stopped) timer = setTimeout(poll, 2000);
    };
    timer = setTimeout(poll, 2000);
    return () => {
      stopped = true;
      clearTimeout(timer);
    };
  }, [id, working, reload]);

  return { page, error, loading, reload, setData, working };
}
