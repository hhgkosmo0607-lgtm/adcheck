import Link from "next/link";
import { APP_NAME } from "@/domain/shared/navigation";
import { cx } from "@/ui/shared";

/** 글자 로고: 파란 네모 안의 체크 표시 + 서비스 이름 */
export function Logo({ href, large, onClick }: { href?: string; large?: boolean; onClick?: () => void }) {
  const mark = (
    <>
      <span className={cx("flex shrink-0 items-center justify-center rounded-lg bg-accent text-accent-ink", large ? "h-9 w-9" : "h-7 w-7")}>
        <svg viewBox="0 0 24 24" className={large ? "h-5 w-5" : "h-4 w-4"} fill="none" stroke="currentColor" strokeWidth="3" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
          <path d="M5 12.5l4.5 4.5L19 7.5" />
        </svg>
      </span>
      <span className={cx("font-extrabold tracking-tight text-ink", large ? "text-2xl" : "text-lg")}>{APP_NAME}</span>
    </>
  );
  const className = "inline-flex min-h-10 items-center gap-2 rounded-lg";
  return href ? <Link href={href} onClick={onClick} className={className}>{mark}</Link> : <span className={className}>{mark}</span>;
}
