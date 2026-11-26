"use client";

import { useRouter, useSearchParams } from "next/navigation";
import { Suspense, useState, useSyncExternalStore } from "react";
import { useRepositories } from "@/application/repositories";
import { useAuth } from "@/application/auth/auth-provider";
import { ConsentChecks } from "@/ui/auth/consent";
import { checkRequired, EMPTY_CONSENT, type ConsentInput } from "@/application/auth/consent";
import { useConsent } from "@/application/auth/use-consent";
import { APP_TAGLINE } from "@/domain/shared/navigation";
import { Button, Card, ErrorText, Field, Input } from "@/ui/shared";
import { Logo } from "@/ui/shared/logo";

export default function LoginPage() {
  return (
    <main className="flex flex-1 items-center justify-center bg-wash px-4 py-10">
      <div className="w-full max-w-sm">
        <h1 className="flex justify-center"><Logo href="/" large /></h1>
        <p className="mt-3 mb-8 text-center text-[15px] text-muted">{APP_TAGLINE}</p>
        <Suspense>
          <LoginForm />
        </Suspense>
      </div>
    </main>
  );
}

const noSubscribe = () => () => {};

function LoginForm() {
  const router = useRouter();
  const params = useSearchParams();
  const { refresh, gateway } = useAuth();
  const { authMode, rememberLogin, savedEmail, setRememberLogin, setSavedEmail, signIn, signUp } = gateway;
  const repositories = useRepositories();
  const { rememberConsent } = useConsent();
  const [mode, setMode] = useState<"login" | "signup">("login");
  // 아이디 저장: 저장해 둔 이메일을 미리 채운다 (고치기 전까지). 서버에서 그릴 때는 비어 있음
  const storedEmail = useSyncExternalStore(noSubscribe, savedEmail, () => "");
  const [typed, setEmail] = useState<string | null>(null);
  const email = typed ?? storedEmail;
  const [saveIdPicked, setSaveId] = useState<boolean | null>(null);
  const saveId = saveIdPicked ?? storedEmail !== "";
  const [password, setPassword] = useState("");
  const [consent, setConsent] = useState<ConsentInput>(EMPTY_CONSENT);
  // 자동 로그인: 고르기 전에는 지난번 값. 서버에서 그릴 때는 localStorage가 없으니 기본(켬)
  const saved = useSyncExternalStore(noSubscribe, rememberLogin, () => true);
  const [picked, setRemember] = useState<boolean | null>(null);
  const remember = picked ?? saved;
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<unknown>(null);
  const [notice, setNotice] = useState<string | null>(null);

  // 로그인 뒤에는 우리 사이트 안의 주소로만 보낸다 (외부 주소로 보내는 피싱 링크 방지)
  const requested = params.get("next");
  const next = requested && /^\/(?![/\\])/.test(requested) ? requested : "/home";

  async function submit(e: React.FormEvent) {
    e.preventDefault();
    setBusy(true);
    setError(null);
    try {
      // 로그인 정보를 어디에 둘지 먼저 정한다 (자동 로그인이면 브라우저를 닫아도 유지)
      setRememberLogin(remember);
      setSavedEmail(saveId ? email.trim() : null);
      if (mode === "signup") {
        checkRequired(consent);
        const needsConfirm = await signUp(email, password);
        if (needsConfirm) {
          rememberConsent(consent);
          setNotice("확인 메일을 보냈어요. 메일의 링크를 누른 뒤 로그인해 주세요.");
          setMode("login");
          return;
        }
        await repositories.account.saveConsent(consent);
      } else {
        await signIn(email, password);
      }
      await refresh();
      router.replace(next);
    } catch (err) {
      setError(err);
    } finally {
      setBusy(false);
    }
  }

  return (
    <Card>
      <form onSubmit={submit} className="space-y-4">
        {authMode === "dev" && (
          <p className="rounded-lg bg-wash px-3 py-2 text-xs text-muted">
            개발 모드예요. 비밀번호 없이 이메일만 넣으면 로그인돼요
          </p>
        )}
        <Field label="이메일">
          <Input type="email" required autoComplete="email" value={email} onChange={(e) => setEmail(e.target.value)} />
        </Field>
        {authMode === "supabase" && (
          <Field label="비밀번호" hint={mode === "signup" ? "6자 이상" : undefined}>
            <Input
              type="password"
              required
              minLength={6}
              autoComplete={mode === "signup" ? "new-password" : "current-password"}
              value={password}
              onChange={(e) => setPassword(e.target.value)}
            />
          </Field>
        )}
        <div className="flex flex-wrap items-center gap-x-5 gap-y-1 text-sm">
          <label className="flex min-h-10 items-center gap-2">
            <input type="checkbox" checked={saveId} onChange={(e) => setSaveId(e.target.checked)} />
            <span>아이디 저장</span>
          </label>
          <label className="flex min-h-10 items-center gap-2">
            <input type="checkbox" checked={remember} onChange={(e) => setRemember(e.target.checked)} />
            <span>자동 로그인</span>
          </label>
          <span className="text-xs text-muted">공용 컴퓨터에서는 꺼 주세요</span>
        </div>
        {mode === "signup" && <ConsentChecks value={consent} onChange={setConsent} />}
        {notice && <p role="status" className="rounded-lg bg-ok/10 px-3 py-2 text-sm text-ok">{notice}</p>}
        <ErrorText error={error} />
        <Button type="submit" busy={busy} className="w-full">
          {mode === "login" ? "로그인" : "가입하기"}
        </Button>
        <button
          type="button"
          className="min-h-10 w-full rounded-lg text-center text-sm text-muted hover:text-ink"
          onClick={() => {
            setMode(mode === "login" ? "signup" : "login");
            setError(null);
          }}
        >
          {mode === "login" ? "처음이신가요? 이메일로 가입하기" : "이미 계정이 있어요"}
        </button>
      </form>
    </Card>
  );
}
