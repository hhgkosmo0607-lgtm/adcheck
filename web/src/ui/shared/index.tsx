"use client";

import Link from "next/link";
import type { ComponentProps, ReactNode } from "react";

export function cx(...parts: (string | false | null | undefined)[]) {
  return parts.filter(Boolean).join(" ");
}

type ButtonVariant = "primary" | "secondary" | "ghost" | "danger";
type ButtonProps = ComponentProps<"button"> & { variant?: ButtonVariant; busy?: boolean; size?: "md" | "sm" };

/** 단추·링크 단추가 같이 쓰는 모양. 주 단추(파랑 채움)는 한 화면에 하나만 둔다. */
function buttonClass(variant: ButtonVariant, size: "md" | "sm" = "md") {
  return cx(
    "inline-flex items-center justify-center gap-2 rounded-lg font-semibold transition-colors",
    size === "md" ? "min-h-11 px-4 py-2 text-[15px]" : "min-h-9 px-3 py-1.5 text-sm",
    "disabled:cursor-not-allowed disabled:opacity-50",
    variant === "primary" && "bg-accent text-accent-ink hover:bg-accent-strong",
    variant === "secondary" && "border border-line bg-surface text-ink hover:border-accent hover:text-accent-strong",
    variant === "ghost" && "text-muted hover:bg-wash hover:text-ink",
    variant === "danger" && "border border-bad/30 bg-surface text-bad hover:bg-bad/5",
  );
}

export function Button({ variant = "primary", size, busy, className, children, disabled, ...rest }: ButtonProps) {
  return (
    <button {...rest} disabled={disabled || busy} className={cx(buttonClass(variant, size), className)}>
      {busy && <Spinner small />}
      {children}
    </button>
  );
}

export function LinkButton({ href, children, variant = "primary", size, className }: { href: string; children: ReactNode; variant?: "primary" | "secondary" | "ghost"; size?: "md" | "sm"; className?: string }) {
  return (
    <Link href={href} className={cx(buttonClass(variant, size), className)}>
      {children}
    </Link>
  );
}

export function Card({ children, className, id }: { children: ReactNode; className?: string; id?: string }) {
  return <section id={id} className={cx("rounded-2xl border border-line bg-surface p-5 sm:p-6", className)}>{children}</section>;
}

/** 화면 제목. sub는 제목 아래 한 줄 설명, action은 오른쪽(좁으면 아래) 단추 */
export function PageTitle({ title, sub, action }: { title: string; sub?: string; action?: ReactNode }) {
  return (
    <div className="mb-6 flex flex-wrap items-end justify-between gap-x-4 gap-y-3 sm:mb-8">
      <div className="min-w-0">
        <h1 className="text-2xl font-bold leading-tight tracking-tight sm:text-[28px]">{title}</h1>
        {sub && <p className="mt-1.5 text-[15px] text-muted">{sub}</p>}
      </div>
      {action}
    </div>
  );
}

export function Field({ label, hint, children }: { label: string; hint?: string; children: ReactNode }) {
  return (
    <label className="block">
      <span className="mb-1.5 block text-sm font-semibold">{label}</span>
      {children}
      {hint && <span className="mt-1 block text-xs text-muted">{hint}</span>}
    </label>
  );
}

const inputClass =
  "w-full min-h-11 rounded-lg border border-line bg-surface px-3.5 py-2.5 text-[15px] outline-none transition-colors placeholder:text-muted/70 hover:border-muted/50 focus:border-accent focus:ring-2 focus:ring-accent/25";

export function Input(props: ComponentProps<"input">) {
  return <input {...props} className={cx(inputClass, props.className)} />;
}

export function Textarea(props: ComponentProps<"textarea">) {
  return <textarea {...props} className={cx(inputClass, "min-h-28 resize-y", props.className)} />;
}

export function Chip({ children, tone = "neutral" }: { children: ReactNode; tone?: "neutral" | "ok" | "warn" | "bad" | "accent" }) {
  return (
    <span
      className={cx(
        "inline-flex items-center rounded-full px-2.5 py-0.5 text-xs font-semibold",
        tone === "neutral" && "bg-wash text-muted",
        tone === "ok" && "bg-ok/10 text-ok",
        tone === "warn" && "bg-warn/10 text-warn",
        tone === "bad" && "bg-bad/10 text-bad",
        tone === "accent" && "bg-tint text-accent-strong",
      )}
    >
      {children}
    </span>
  );
}

export function Spinner({ small }: { small?: boolean }) {
  return (
    <span
      role="status"
      aria-label="불러오는 중"
      className={cx("inline-block animate-spin rounded-full border-2 border-current border-r-transparent", small ? "h-4 w-4" : "h-6 w-6 text-accent")}
    />
  );
}

export function ErrorText({ error }: { error: unknown }) {
  if (!error) return null;
  const message = error instanceof Error ? error.message : String(error);
  return <p role="alert" className="rounded-lg border border-bad/20 bg-bad/5 px-3.5 py-2.5 text-sm text-bad">{message}</p>;
}

/** 빈 상태: 무엇이 없는지 한 줄, 다음에 할 일 하나 */
export function Empty({ children }: { children: ReactNode }) {
  return <div className="rounded-2xl border border-dashed border-line px-6 py-12 text-center text-[15px] text-muted">{children}</div>;
}
