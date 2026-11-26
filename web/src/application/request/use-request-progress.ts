"use client";

import { useEffect } from "react";
import { useRepositories } from "../repositories";
import { useLoad } from "../shared/use-load";

export function useRequestProgress(id: string) {
  const repositories = useRepositories();
  const { data: request, error, loading, reload, setData } = useLoad(
    () => repositories.request.get({ id }),
    [id],
  );

  const working = request?.status === "QUEUED" || request?.status === "RUNNING";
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

  return { request, error, loading, reload, setData, working };
}
