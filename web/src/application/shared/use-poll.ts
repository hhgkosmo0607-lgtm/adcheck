"use client";

import { useEffect, useRef } from "react";

/** 다시 읽는 간격: 처음 1분은 2초, 10분까지는 5초, 그 뒤로는 30초. 멈춘 작업이나 이어지는 오류가 서버를 계속 두드리지 않게 한다 */
export function pollDelay(elapsedMs: number): number {
  return elapsedMs < 60_000 ? 2000 : elapsedMs < 600_000 ? 5000 : 30_000;
}

/**
 * key가 비어 있지 않은 동안 tick을 되풀이한다. 한 번의 조회가 끝난 뒤에 다음 간격을 잰다.
 * key가 바뀌면(읽을 대상이 바뀌면) 간격을 처음부터 다시 잰다. 화면을 나가면 멈춘다.
 */
export function usePoll(key: string, tick: () => Promise<unknown>) {
  const latest = useRef(tick);
  useEffect(() => {
    latest.current = tick;
  });
  useEffect(() => {
    if (!key) return;
    let stopped = false;
    let timer: ReturnType<typeof setTimeout>;
    const started = Date.now();
    const poll = async () => {
      await latest.current();
      if (!stopped) timer = setTimeout(poll, pollDelay(Date.now() - started));
    };
    timer = setTimeout(poll, pollDelay(0));
    return () => {
      stopped = true;
      clearTimeout(timer);
    };
  }, [key]);
}
