"use client";

import { useCallback, useEffect, useState } from "react";
import { isWorking } from "@/domain/page/page";
import type { PageView } from "@/domain/page/types";
import { useRepositories } from "../repositories";

export interface MadeEntry {
  page: PageView | null;
  error: unknown;
}

/**
 * 만들기 결과 화면: 여러 글을 한 번에 읽고, 만드는 중인 글만 조회가 끝난 2초 뒤 다시 읽는다.
 * 다 끝나거나 화면을 나가면 멈춘다. 끝난 글은 다시 읽지 않아 고친 내용을 덮지 않는다.
 */
export function useMadePages(ids: readonly string[]) {
  const repositories = useRepositories();
  const [entries, setEntries] = useState<Record<string, MadeEntry>>({});

  const load = useCallback(async (id: string) => {
    try {
      const page = await repositories.page.get({ id });
      setEntries(prev => ({ ...prev, [id]: { page, error: null } }));
    } catch (error) {
      setEntries(prev => ({ ...prev, [id]: { page: prev[id]?.page ?? null, error } }));
    }
  }, [repositories]);

  const key = ids.join(",");
  useEffect(() => {
    for (const id of key.split(",").filter(Boolean)) void load(id);
  }, [key, load]);

  const working = ids.filter(id => isWorking(entries[id]?.page?.status)).join(",");
  useEffect(() => {
    if (!working) return;
    let stopped = false;
    let timer: ReturnType<typeof setTimeout>;
    const poll = async () => {
      await Promise.all(working.split(",").map(load));
      if (!stopped) timer = setTimeout(poll, 2000);
    };
    timer = setTimeout(poll, 2000);
    return () => {
      stopped = true;
      clearTimeout(timer);
    };
  }, [working, load]);

  return {
    entries,
    reload: load,
    /** 고친 결과(다시 검수한 글)로 바꾼다 */
    setPage(id: string, page: PageView) {
      setEntries(prev => ({ ...prev, [id]: { page, error: null } }));
    },
  };
}
