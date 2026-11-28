"use client";

import { useState } from "react";
import { clashesFromError, mergeClashes } from "@/domain/product/facts";
import type { Clash } from "@/domain/product/store-types";
import { useRepositories } from "../repositories";
import { ApiError } from "../shared/api-error";
import { useLoad } from "../shared/use-load";

/**
 * 사실 목록의 동작: 확정·버리기·고치기·새 값으로 바꾸기·지금 값 유지·되돌리기·지우기, 값이 다른 사실의 짝 목록.
 * 끝나면 onChanged로 제품을 다시 읽게 한다. 짝 목록을 읽지 못해도(서버에 아직 없음) 다른 동작은 그대로 쓴다.
 */
export function useFactStore(productId: string, onChanged: () => void) {
  const { product } = useRepositories();
  const listed = useLoad(() => product.factClashes({ id: productId }), [productId]);
  /** 확정이 409로 막혀 받은 짝 */
  const [refused, setRefused] = useState<Clash[]>([]);
  /** 처리 중인 사실의 id */
  const [busy, setBusy] = useState<string | null>(null);
  const [error, setError] = useState<unknown>(null);

  async function run(factId: string, action: () => Promise<unknown>, onRefused?: (e: unknown) => boolean): Promise<boolean> {
    if (busy) return false;
    setBusy(factId);
    setError(null);
    try {
      await action();
      setRefused(prev => prev.filter(c => c.pending.id !== factId && c.current.id !== factId));
      onChanged();
      void listed.reload();
      return true;
    } catch (e) {
      if (!onRefused?.(e)) setError(e);
      return false;
    } finally {
      setBusy(null);
    }
  }

  return {
    busy,
    error,
    clashes: mergeClashes(listed.data ?? [], refused),
    /** 짝 목록을 읽지 못한 오류 (그 구역에만 보인다) */
    clashError: listed.error,
    /** 값이 다른 확정 사실이 있으면 확정하지 않고 비교 칸에 짝을 보인다 */
    confirm(factId: string) {
      return run(factId, () => product.confirmFact({ factId }), e => {
        const found = e instanceof ApiError && e.status === 409 ? clashesFromError(e.body) : [];
        if (found.length === 0) return false;
        setRefused(prev => mergeClashes(prev, found));
        return true;
      });
    },
    /** 확정 대기 버리기 = 지금 값 유지 (기존 사실 삭제 경로) */
    discard(factId: string) {
      return run(factId, () => product.removeFact({ id: productId, factId }));
    },
    /** 새 값으로 바꾸기: 옛 사실은 이전 값이 된다 */
    adopt(clash: Clash) {
      return run(clash.pending.id, () => product.adoptFact({ factId: clash.pending.id }, { replaces: clash.current.id }));
    },
    /** 확정 사실 지우기. 그 사실이 낀 짝도 함께 사라진다 */
    remove(factId: string) {
      return run(factId, () => product.removeFact({ id: productId, factId }));
    },
    /** 사실 고치기. 다른 확정 사실과 값이 달라지면 서버가 409로 막고 이유를 보인다 */
    edit(factId: string, input: { content: string; evidence?: string }) {
      return run(factId, () => product.updateFact({ id: productId, factId }, input));
    },
    /** 이전 값을 다시 확정으로 */
    restore(factId: string) {
      return run(factId, () => product.restoreFact({ factId }));
    },
  };
}
