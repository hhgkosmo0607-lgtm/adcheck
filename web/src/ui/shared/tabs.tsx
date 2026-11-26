"use client";

import type { ReactNode } from "react";
import { cx } from "@/ui/shared";

export interface TabItem {
  id: string;
  label: string;
  /** 이름 옆의 작은 표시 (개수·상태 칩) */
  badge?: ReactNode;
}

/** 패널의 id. 탭 단추의 aria-controls와 맞춘다 */
export function tabPanelId(group: string, id: string): string {
  return `${group}-panel-${id}`;
}

/**
 * 탭 줄. 좁은 화면에서는 줄바꿈하지 않고 옆으로 민다.
 * 고른 탭은 파란 밑줄 하나로만 표시한다. ←/→로 옆 탭으로 옮긴다.
 */
export function Tabs({ group, label, tabs, active, onChange }: { group: string; label: string; tabs: TabItem[]; active: string; onChange: (id: string) => void }) {
  function onKey(e: React.KeyboardEvent<HTMLDivElement>) {
    if (e.key !== "ArrowRight" && e.key !== "ArrowLeft") return;
    const at = tabs.findIndex(t => t.id === active);
    const next = tabs[(at + (e.key === "ArrowRight" ? 1 : -1) + tabs.length) % tabs.length];
    if (!next) return;
    e.preventDefault();
    onChange(next.id);
    e.currentTarget.querySelector<HTMLElement>(`[data-tab="${next.id}"]`)?.focus();
  }
  return (
    <div role="tablist" aria-label={label} onKeyDown={onKey} className="-mx-4 flex gap-1 overflow-x-auto border-b border-line px-4 sm:mx-0 sm:px-0">
      {tabs.map(tab => {
        const on = tab.id === active;
        return (
          <button key={tab.id} type="button" role="tab" data-tab={tab.id} id={`${group}-tab-${tab.id}`} aria-selected={on} aria-controls={tabPanelId(group, tab.id)}
            tabIndex={on ? 0 : -1} onClick={() => onChange(tab.id)}
            className={cx(
              "-mb-px flex min-h-11 shrink-0 items-center gap-2 border-b-2 px-3 text-[15px] whitespace-nowrap",
              on ? "border-accent font-bold text-accent-strong" : "border-transparent font-medium text-muted hover:text-ink",
            )}>
            {tab.label}
            {tab.badge}
          </button>
        );
      })}
    </div>
  );
}

export function TabPanel({ group, id, children, className }: { group: string; id: string; children: ReactNode; className?: string }) {
  return <div role="tabpanel" id={tabPanelId(group, id)} aria-labelledby={`${group}-tab-${id}`} className={className}>{children}</div>;
}
