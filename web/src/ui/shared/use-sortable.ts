"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import type { KeyboardEvent, PointerEvent } from "react";
import { movePhoto } from "@/domain/product/photo-order";

/** 터치는 이만큼 누르고 있어야 끌기가 시작된다 (그 전에 움직이면 화면 스크롤) */
const TOUCH_HOLD_MS = 200;
/** 마우스는 이만큼 움직여야 끌기가 시작된다 (그냥 누르기와 구분) */
const MOUSE_START_PX = 6;
const TOUCH_CANCEL_PX = 8;

type Drag = { from: number; over: number };

/**
 * 끌어 놓기로 순서 바꾸기. 마우스·터치(살짝 길게 누른 뒤 끌기)·키보드(←/→)를 모두 받는다.
 * 끄는 동안에는 옮겨질 순서를 미리 보여 주고, 놓으면 onMove(from, to)를 한 번 부른다.
 * 각 칸에 itemProps(i)를 펼쳐 붙인다. 칸 안의 버튼(× 등)을 누를 때는 끌기를 시작하지 않는다.
 */
export function useSortable<T>(items: readonly T[], onMove: (from: number, to: number) => void, disabled = false) {
  const [drag, setDragState] = useState<Drag | null>(null);
  const pending = useRef<{ index: number; x: number; y: number; touch: boolean; timer?: ReturnType<typeof setTimeout> } | null>(null);
  const dragRef = useRef<Drag | null>(null);
  // 이벤트 처리기가 최신 끌기 상태를 읽도록 상태와 함께 바꾼다
  const setDrag = useCallback((next: Drag | null) => {
    dragRef.current = next;
    setDragState(next);
  }, []);

  const indexAt = useCallback((x: number, y: number): number | null => {
    const el = document.elementFromPoint(x, y)?.closest<HTMLElement>("[data-sort-index]");
    return el ? Number(el.dataset.sortIndex) : null;
  }, []);

  // 터치로 끄는 동안 화면이 같이 스크롤되지 않게 막는다
  useEffect(() => {
    if (!drag) return;
    const stop = (e: TouchEvent) => e.preventDefault();
    document.addEventListener("touchmove", stop, { passive: false });
    return () => document.removeEventListener("touchmove", stop);
  }, [drag]);

  function start(index: number) {
    pending.current = null;
    setDrag({ from: index, over: index });
  }

  function onPointerDown(index: number, e: PointerEvent<HTMLElement>) {
    if (disabled || e.button !== 0 || (e.target as HTMLElement).closest("button")) return;
    const touch = e.pointerType !== "mouse";
    pending.current = { index, x: e.clientX, y: e.clientY, touch };
    if (touch) pending.current.timer = setTimeout(() => start(index), TOUCH_HOLD_MS);
    (e.currentTarget as HTMLElement).setPointerCapture?.(e.pointerId);
  }

  function onPointerMove(e: PointerEvent<HTMLElement>) {
    const p = pending.current;
    if (p) {
      const moved = Math.hypot(e.clientX - p.x, e.clientY - p.y);
      if (p.touch && moved > TOUCH_CANCEL_PX) { clearTimeout(p.timer); pending.current = null; }
      else if (!p.touch && moved > MOUSE_START_PX) start(p.index);
      return;
    }
    const d = dragRef.current;
    if (!d) return;
    e.preventDefault();
    const over = indexAt(e.clientX, e.clientY);
    if (over !== null && over !== d.over) setDrag({ ...d, over });
  }

  function onPointerEnd() {
    if (pending.current) { clearTimeout(pending.current.timer); pending.current = null; }
    const d = dragRef.current;
    setDrag(null);
    if (d && d.from !== d.over) onMove(d.from, d.over);
  }

  function onKeyDown(index: number, e: KeyboardEvent<HTMLElement>) {
    if (disabled) return;
    const to = e.key === "ArrowLeft" ? index - 1 : e.key === "ArrowRight" ? index + 1 : null;
    if (to === null || to < 0 || to >= items.length) return;
    e.preventDefault();
    onMove(index, to);
  }

  /** 끄는 동안 미리 보여 줄 순서 (원래 자리 번호와 함께) */
  const order = drag ? movePhoto(items.map((item, i) => ({ item, i })), drag.from, drag.over) : items.map((item, i) => ({ item, i }));

  function itemProps(position: number, original: number) {
    return {
      "data-sort-index": position,
      tabIndex: disabled ? -1 : 0,
      onPointerDown: (e: PointerEvent<HTMLElement>) => onPointerDown(original, e),
      onPointerMove,
      onPointerUp: onPointerEnd,
      onPointerCancel: onPointerEnd,
      onKeyDown: (e: KeyboardEvent<HTMLElement>) => onKeyDown(original, e),
      onContextMenu: (e: { preventDefault: () => void }) => { if (dragRef.current || pending.current?.touch) e.preventDefault(); },
      style: { touchAction: drag ? "none" : "pan-y", userSelect: "none" as const, WebkitUserSelect: "none" as const },
    };
  }

  return { order, dragging: drag?.from ?? null, itemProps };
}
