"use client";

import { createContext, useCallback, useContext, useEffect, useRef, useState } from "react";
import { Button } from "@/ui/shared";

import { useRepositories } from "@/application/repositories";

type Options = { title: string; message?: string; confirmLabel?: string; danger?: boolean; acknowledgement?: string };
type Ask = (options: Options | string) => Promise<boolean>;

const ConfirmContext = createContext<Ask>(async () => false);

/**
 * 화면 안에서 확인받는 창. 브라우저 기본 confirm()은 앱 안 브라우저나 "대화상자 더 표시 안 함" 상태에서
 * 조용히 '취소'를 돌려줘서, 게시처럼 중요한 버튼이 눌러도 아무 일 없는 것처럼 보인다.
 */
export function ConfirmProvider({ children }: { children: React.ReactNode }) {
  const { browser } = useRepositories();
  const [understood, setUnderstood] = useState(false);
  const [open, setOpen] = useState<Options | null>(null);
  const resolver = useRef<((ok: boolean) => void) | null>(null);

  const ask = useCallback<Ask>((options) => {
    const o = typeof options === "string" ? { title: options } : options;
    return new Promise<boolean>((resolve) => {
      resolver.current?.(false);
      resolver.current = resolve;
      setUnderstood(false);
      setOpen(o);
    });
  }, []);

  const close = useCallback((ok: boolean) => {
    resolver.current?.(ok);
    resolver.current = null;
    setOpen(null);
  }, []);

  useEffect(() => {
    if (!open) return;
    const onKey = (e: KeyboardEvent) => e.key === "Escape" && close(false);
    return browser.onKeyDown(onKey);
  }, [open, close, browser]);

  return (
    <ConfirmContext.Provider value={ask}>
      {children}
      {open && (
        <div
          className="fixed inset-0 z-50 flex items-end justify-center bg-black/40 p-4 sm:items-center"
          onClick={() => close(false)}
          role="presentation"
        >
          <div
            role="alertdialog"
            aria-modal="true"
            aria-labelledby="confirm-title"
            className="w-full max-w-sm rounded-2xl bg-surface p-5 shadow-xl"
            onClick={(e) => e.stopPropagation()}
          >
            <h2 id="confirm-title" className="text-lg font-bold">
              {open.title}
            </h2>
            {open.message && <p className="mt-1.5 whitespace-pre-line text-[15px] text-muted">{open.message}</p>}
            {open.acknowledgement && <label className="mt-4 flex items-start gap-2 text-sm">
              <input type="checkbox" checked={understood} onChange={e => setUnderstood(e.target.checked)} />
              {open.acknowledgement}
            </label>}
            <div className="mt-5 flex gap-2">
              <Button variant="secondary" className="flex-1" onClick={() => close(false)}>
                취소
              </Button>
              <Button variant={open.danger ? "danger" : "primary"} className="flex-1" disabled={!!open.acknowledgement && !understood} onClick={() => close(true)} autoFocus>
                {open.confirmLabel ?? "확인"}
              </Button>
            </div>
          </div>
        </div>
      )}
    </ConfirmContext.Provider>
  );
}

export const useConfirm = () => useContext(ConfirmContext);
