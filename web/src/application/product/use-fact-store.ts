"use client";

import { useState } from "react";
import { clashesFromError, keepBothRequest, type FactReview } from "@/domain/product/facts";
import type { Clash } from "@/domain/product/store-types";
import { useRepositories } from "../repositories";
import { ApiError } from "../shared/api-error";

/**
 * 사실 목록의 동작: 확정·버리기·고치기·새 값으로 바꾸기·둘 다 확정·되돌리기·지우기, 값이 다른 사실의 짝 목록.
 * 끝나면 사실과 비교 결과를 제품 상세에서 함께 다시 읽는다.
 */
export function useFactStore(productId: string, onChanged: () => void, review?: FactReview) {
  const { product } = useRepositories();
  /** 409에서 받은 짝은 새 제품 상세가 도착할 때까지만 보인다. */
  const [refusal, setRefusal] = useState<{ review?: FactReview; clashes: Clash[] } | null>(null);
  /** 처리 중인 사실의 id */
  const [busy, setBusy] = useState<string | null>(null);
  const [error, setError] = useState<unknown>(null);

  async function run(factId: string, action: () => Promise<unknown>, onRefused?: (e: unknown) => boolean): Promise<boolean> {
    if (busy) return false;
    setBusy(factId);
    setError(null);
    try {
      await action();
      setRefusal(null);
      onChanged();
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
    refused: refusal && refusal.review === review ? refusal.clashes : [],
    /** 값이 다른 확정 사실이 있으면 확정하지 않고 비교 칸에 짝을 보인다 */
    confirm(factId: string) {
      return run(factId, () => product.confirmFact({ factId }), e => {
        const found = e instanceof ApiError && e.status === 409 ? clashesFromError(e.body) : [];
        if (found.length === 0) return false;
        setRefusal({ review, clashes: found });
        onChanged();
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
    keepBoth(clash: Clash) {
      const request = keepBothRequest(clash);
      return run(request.factId, () => product.confirmFact(request));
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
