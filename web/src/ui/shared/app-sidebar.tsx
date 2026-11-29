"use client";

import Link from "next/link";
import { useRef, type ReactNode } from "react";
import { usePathname, useRouter } from "next/navigation";
import { useAuth } from "@/application/auth/auth-provider";
import { ACCOUNT_NAV, activeNav, NAV } from "@/domain/shared/navigation";
import { cx } from "@/ui/shared";
import { CreditsMeter } from "./credits-meter";
import { Logo } from "./logo";

const ICONS: Record<string, ReactNode> = {
  "/home": <path d="M4 11l8-7 8 7v8a1 1 0 0 1-1 1h-4v-6h-6v6H5a1 1 0 0 1-1-1z" />,
  // 만들기: 연필
  "/make": <><path d="M4 20h4L19 9l-4-4L4 16z" /><path d="M13.5 6.5l4 4" /></>,
  // 내 저장소: 서랍장
  "/store": <><path d="M4 6a2 2 0 0 1 2-2h12a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2z" /><path d="M4 12h16M10 8h4M10 16h4" /></>,
  // 받은 글 검수: 글 + 확인 표시
  "/check": <><path d="M14 3H7a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h4" /><path d="M14 3v5h5M14 3l5 5v3" /><path d="M13 17.5l2.5 2.5 5-5" /></>,
};

const rowClass = "flex min-h-10 w-full items-center gap-2.5 rounded-lg px-3 text-left text-[15px]";

/** 왼쪽 메뉴의 내용: 로고 → 메뉴 → 계정. 넓은 화면의 고정 사이드바와 좁은 화면의 서랍이 같이 쓴다. */
function SidebarContent({ accountAction, onNavigate, close }: { accountAction?: ReactNode; onNavigate?: () => void; close?: ReactNode }) {
  const { session, signOut } = useAuth();
  const router = useRouter();
  const pathname = usePathname();
  const current = activeNav(pathname);
  const logout = async () => {
    await signOut();
    router.replace("/login");
  };

  return (
    <div className="flex h-full flex-col gap-6 overflow-y-auto px-3 py-4">
      <div className="flex items-center justify-between pl-2">
        <Logo href="/home" onClick={onNavigate} />
        {close}
      </div>
      <nav aria-label="메뉴" className="flex flex-col gap-1">
        {NAV.map((item) => {
          const active = current === item.href;
          return (
            <Link
              key={item.href}
              href={item.href}
              onClick={onNavigate}
              aria-current={active ? "page" : undefined}
              className={cx(rowClass, active ? "bg-tint font-bold text-accent-strong" : "font-medium text-muted hover:bg-line/50 hover:text-ink")}
            >
              <svg viewBox="0 0 24 24" className="h-5 w-5 shrink-0" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
                {ICONS[item.href]}
              </svg>
              {item.label}
            </Link>
          );
        })}
      </nav>
      {/* 아래쪽: 이번 달 남은 횟수 → 브랜드 설정 → AI 연결 → 로그아웃 → 계정 삭제 순서 */}
      <div className="mt-auto border-t border-line pt-3 text-sm">
        <CreditsMeter />
        <p className="truncate px-3 pb-1 text-xs text-muted" title={session?.email}>{session?.email ?? "내 계정"}</p>
        {ACCOUNT_NAV.map((item) => (
          <Link key={item.href} href={item.href} onClick={onNavigate} aria-current={current === item.href ? "page" : undefined}
            className={cx(rowClass, "text-sm font-medium text-muted hover:bg-line/50 hover:text-ink aria-[current=page]:bg-tint aria-[current=page]:font-bold aria-[current=page]:text-accent-strong")}>
            {item.label}
          </Link>
        ))}
        <button type="button" onClick={() => { onNavigate?.(); void logout(); }} className={cx(rowClass, "text-sm font-medium text-muted hover:bg-line/50 hover:text-ink")}>
          로그아웃
        </button>
        {/* 확인 창이 서랍 뒤에 가리지 않게, 누르면 서랍부터 닫는다 */}
        <div onClickCapture={onNavigate}>{accountAction}</div>
      </div>
    </div>
  );
}

/**
 * 로그인 뒤 모든 화면의 왼쪽 메뉴.
 * 넓은 화면(lg 이상): 화면 높이에 붙은 고정 사이드바.
 * 좁은 화면: 위에 얇은 막대(로고 + 메뉴 단추), 단추를 누르면 서랍이 열린다.
 * 서랍은 <dialog>라서 Esc로 닫히고, 닫히면 초점이 메뉴 단추로 돌아온다.
 */
export function AppSidebar({ accountAction }: { accountAction?: ReactNode }) {
  const drawer = useRef<HTMLDialogElement>(null);
  const close = () => drawer.current?.close();

  return (
    <>
      <aside className="sticky top-0 hidden h-dvh w-60 shrink-0 border-r border-line bg-wash lg:block">
        <SidebarContent accountAction={accountAction} />
      </aside>

      <header className="sticky top-0 z-20 flex h-14 items-center justify-between border-b border-line bg-surface px-4 lg:hidden">
        <Logo href="/home" />
        <button type="button" aria-label="메뉴 열기" aria-haspopup="dialog" onClick={() => drawer.current?.showModal()}
          className="-mr-2 flex h-11 w-11 items-center justify-center rounded-lg text-ink hover:bg-wash">
          <svg viewBox="0 0 24 24" className="h-6 w-6" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" aria-hidden="true">
            <path d="M4 7h16M4 12h16M4 17h16" />
          </svg>
        </button>
      </header>

      <dialog ref={drawer} aria-label="메뉴"
        // 서랍 바깥(어두운 배경)을 누르면 닫는다
        onClick={(e) => { if (e.target === e.currentTarget) close(); }}
        className="m-0 h-dvh max-h-none w-72 max-w-[85vw] border-r border-line bg-wash p-0 text-ink backdrop:bg-ink/40 lg:hidden">
        <SidebarContent accountAction={accountAction} onNavigate={close} close={
          <button type="button" aria-label="메뉴 닫기" onClick={close} className="flex h-11 w-11 items-center justify-center rounded-lg text-muted hover:bg-line/50 hover:text-ink">
            <svg viewBox="0 0 24 24" className="h-5 w-5" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" aria-hidden="true">
              <path d="M6 6l12 12M18 6L6 18" />
            </svg>
          </button>
        } />
      </dialog>
    </>
  );
}
