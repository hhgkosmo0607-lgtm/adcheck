"use client";

import { usePathname, useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import { useConsent } from "@/application/auth/use-consent";
import { useAuth } from "@/application/auth/auth-provider";
import { ConfirmProvider } from "@/ui/shared/confirm";
import { DeleteAccount } from "./delete-account";
import { ConsentGate } from "./consent";
import { SiteHeader } from "@/ui/shared/site-header";
import { Spinner } from "@/ui/shared";

/** 로그인한 사용자만 보는 화면의 틀. 로그인 전이면 로그인 화면으로 보낸다. */
export function AppShell({ children }: { children: React.ReactNode }) {
  const { session, loading } = useAuth();
  const { needsConsent } = useConsent();
  const router = useRouter();
  const pathname = usePathname();

  // 동의 기록이 없으면(이메일 인증 뒤 첫 로그인, 약관 개정) 화면 대신 동의를 받는다
  const [consent, setConsent] = useState<"checking" | "needed" | "ok">("checking");

  useEffect(() => {
    if (!loading && !session) router.replace(`/login?next=${encodeURIComponent(pathname)}`);
  }, [loading, session, router, pathname]);

  useEffect(() => {
    if (!session) return;
    let alive = true;
    needsConsent()
      .then((needed) => alive && setConsent(needed ? "needed" : "ok"))
      // 확인에 실패하면 막지 않는다. 각 화면이 오류를 보여준다.
      .catch(() => alive && setConsent("ok"));
    return () => {
      alive = false;
    };
  }, [session, needsConsent]);

  if (loading || !session || consent === "checking") {
    return (
      <div className="flex flex-1 items-center justify-center text-muted">
        <Spinner />
      </div>
    );
  }

  return (
    <ConfirmProvider>
      <div className="flex flex-1 flex-col">
        <SiteHeader accountAction={<DeleteAccount />} />
        <main className="mx-auto w-full max-w-5xl flex-1 px-4 py-6 sm:py-8">
          {consent === "needed" ? <ConsentGate onDone={() => setConsent("ok")} /> : children}
        </main>
      </div>
    </ConfirmProvider>
  );
}
