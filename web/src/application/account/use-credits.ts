"use client";

import { useRepositories } from "@/application/repositories";
import { useLoad } from "@/application/shared/use-load";

/** 이번 달 남은 제작 크레딧. deps가 바뀌면(예: 화면 이동) 다시 읽는다. 못 읽으면 data가 null이다. */
export function useCredits(deps: unknown[] = []) {
  const { account } = useRepositories();
  return useLoad(() => account.credits(), deps);
}
