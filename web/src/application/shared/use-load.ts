"use client";

import { useCallback, useEffect, useRef, useState } from "react";

/** 화면에 들어올 때(그리고 deps가 바뀔 때) 불러오고, reload()로 다시 불러온다. */
export function useLoad<T>(load: () => Promise<T>, deps: unknown[] = []) {
  const [data, setData] = useState<T | null>(null);
  const [error, setError] = useState<unknown>(null);
  const [loading, setLoading] = useState(true);
  const latest = useRef(load);
  const requestNumber = useRef(0);

  useEffect(() => {
    latest.current = load;
  });

  const reload = useCallback(async () => {
    const number = ++requestNumber.current;
    setLoading(true);
    try {
      const result = await latest.current();
      if (number !== requestNumber.current) return;
      setData(result);
      setError(null);
    } catch (e) {
      if (number === requestNumber.current) setError(e);
    } finally {
      if (number === requestNumber.current) setLoading(false);
    }
  }, []);

  const key = JSON.stringify(deps);
  useEffect(() => {
    const requests = requestNumber;
    // 의존 값이 바뀌면 새 조회의 로딩 상태도 함께 시작한다.
    // eslint-disable-next-line react-hooks/set-state-in-effect
    void reload();
    return () => {
      requests.current++;
    };
  }, [key, reload]);

  return { data, error, loading, reload, setData };
}
