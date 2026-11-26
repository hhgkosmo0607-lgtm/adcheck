"use client";

import Link from "next/link";
import type { ReactNode } from "react";
import { usePathname, useRouter } from "next/navigation";
import { useAuth } from "@/application/auth/auth-provider";
import { cx } from "@/ui/shared";

export const NAV = [
  { href: "/brands", label: "브랜드" },
  { href: "/new", label: "광고 제작" },
  { href: "/home", label: "현황판" },
];

/** 모든 화면 공통 위쪽 메뉴. 로그인 전에도 메뉴를 보여주고(누르면 로그인으로), 오른쪽에 로그인·시작하기. */
export function SiteHeader({ accountAction }: { accountAction?: ReactNode }) {
  const { session, loading, signOut } = useAuth();
  const router = useRouter();
  const pathname = usePathname();
  const logout = async () => {
    await signOut();
    router.replace("/login");
  };

  return (
    <header className="sticky top-0 z-10 border-b border-line bg-background">
      <div className="mx-auto flex h-14 max-w-5xl items-center gap-1 px-4">
        <Link href="/" className="mr-1.5 text-lg font-extrabold tracking-tight sm:mr-3">
          Briefly
        </Link>
        <nav className="flex gap-1 overflow-x-auto [scrollbar-width:none]">
          {NAV.map((n) => (
            <Link
              key={n.href}
              href={n.href}
              className={cx(
                "shrink-0 rounded-lg px-2.5 py-1.5 text-sm font-semibold",
                pathname.startsWith(n.href) ? "bg-ink text-white" : "text-muted hover:text-ink",
              )}
            >
              {n.label}
            </Link>
          ))}
        </nav>
        <div className="ml-auto flex shrink-0 items-center gap-2 pl-2">
          {loading ? null : session ? (
            <>
              <button onClick={logout} className="hidden text-sm text-muted hover:text-ink sm:block" title={session.email}>
                로그아웃
              </button>
              {/* 폰: 메뉴가 빽빽하지 않게 계정 버튼 하나로 (누르면 이메일·로그아웃) */}
              <details className="relative">
                <summary
                  aria-label="계정 메뉴"
                  className="flex h-8 w-8 cursor-pointer list-none items-center justify-center rounded-full border border-line text-muted [&::-webkit-details-marker]:hidden"
                >
                  <svg viewBox="0 0 24 24" className="h-4 w-4" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
                    <circle cx="12" cy="8" r="4" />
                    <path d="M4 21c0-4 4-6 8-6s8 2 8 6" />
                  </svg>
                </summary>
                <div className="absolute right-0 mt-2 w-48 rounded-xl border border-line bg-surface p-2 text-sm shadow-lg">
                  <p className="truncate px-2 py-1 text-xs text-muted">{session.email}</p>
                  <button onClick={logout} className="w-full rounded-lg px-2 py-1.5 text-left font-semibold hover:bg-background">
                    로그아웃
                  </button>
                  <Link href="/account/ai" className="block rounded-lg px-2 py-1.5 font-semibold hover:bg-background">
                    AI 계정 연결
                  </Link>
                  {accountAction}
                </div>
              </details>
            </>
          ) : (
            <Link href="/login" className="rounded-lg bg-ink px-3 py-1.5 text-sm font-semibold text-white">
              로그인
            </Link>
          )}
        </div>
      </div>
    </header>
  );
}
