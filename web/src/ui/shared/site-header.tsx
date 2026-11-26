"use client";

import { useAuth } from "@/application/auth/auth-provider";
import { LinkButton } from "@/ui/shared";
import { Logo } from "./logo";

/** 로그인 전 화면(소개)의 위쪽 막대: 로고와 로그인만. 메뉴는 로그인 뒤 왼쪽 사이드바(app-sidebar)에 있다. */
export function SiteHeader() {
  const { session, loading } = useAuth();
  return (
    <header className="border-b border-line bg-surface">
      <div className="mx-auto flex h-16 max-w-5xl items-center justify-between px-4 sm:px-6">
        <Logo href="/" />
        {loading ? null : session ? (
          <LinkButton href="/home" variant="secondary" size="sm">내 작업으로 가기</LinkButton>
        ) : (
          <LinkButton href="/login" variant="secondary" size="sm">로그인</LinkButton>
        )}
      </div>
    </header>
  );
}
