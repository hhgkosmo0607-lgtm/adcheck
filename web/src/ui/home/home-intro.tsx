"use client";

import Link from "next/link";
import { useAuth } from "@/application/auth/auth-provider";
import { AdBelt } from "@/ui/home/ad-belt";
import { SHOWCASE_ROWS } from "@/domain/home/showcase";
import { SiteHeader } from "@/ui/shared/site-header";
import { cx } from "@/ui/shared";

const STEPS = [
  { n: "1", title: "제품과 사진을 올려요", body: "제품 이름, 장점과 근거, 갤러리 사진 몇 장이면 돼요." },
  { n: "2", title: "AI가 만들어요", body: "기획, 카피, 법규 검수, 사진 고르기, 카드 디자인까지 1분 안팎." },
  { n: "3", title: "확인하고 바로 올려요", body: "카드를 넘겨보고 인스타그램에 바로 게시하거나 내려받아요." },
];

const POINTS = [
  { title: "근거 있는 문장만", body: "적어주신 장점과 근거만 써요. 없는 효능을 지어내지 않아요." },
  { title: "법규 검수를 한 번 더", body: "과장·최상급·질병 표현을 다른 기준으로 다시 걸러요." },
  { title: "실제 사진만", body: "올린 사진을 AI가 보고 카드마다 어울리는 사진을 골라요." },
];

/** 홈: 서비스 소개. 로그인 여부와 상관없이 볼 수 있다. */
export default function HomeIntro() {
  const { session } = useAuth();
  const start = session ? "/new" : "/login";

  return (
    <div className="flex flex-1 flex-col">
      <SiteHeader />

      <section className="mx-auto w-full max-w-5xl px-4 pt-12 pb-10 text-center sm:pt-20">
        <p className="mb-3 text-sm font-semibold text-accent">인스타그램 광고 캐러셀</p>
        <h1 className="text-3xl leading-tight font-extrabold tracking-tight sm:text-5xl">
          요청만 쓰면
          <br />
          광고가 완성돼요
        </h1>
        <p className="mx-auto mt-4 max-w-xl text-[15px] text-muted sm:text-lg">
          기획부터 카피, 법규 검수, 디자인까지 AI가 해요.
          <br className="hidden sm:block" /> 확인하고 인스타그램에 바로 올리기만 하세요.
        </p>
        <div className="mt-7 flex justify-center gap-2">
          <Link href={start} className="rounded-xl bg-accent px-5 py-3 text-[15px] font-semibold text-accent-ink hover:brightness-95">
            {session ? "광고 만들기" : "무료로 시작하기"}
          </Link>
          {session && (
            <Link href="/home" className="rounded-xl border border-line bg-surface px-5 py-3 text-[15px] font-semibold hover:bg-background">
              현황판
            </Link>
          )}
        </div>
      </section>

      {/* 광고 띠 세 줄: 시험으로 만든 예시 광고 (domain/home/showcase.ts). 실제 결과물로 오해하지 않게 예시라고 밝힌다 */}
      <section className="space-y-4 py-4" aria-label="Briefly로 만든 예시 광고 (가상 브랜드)">
        <p className="text-center text-xs text-muted">예시 광고 · 가상 브랜드</p>
        <AdBelt images={SHOWCASE_ROWS[0]} seconds={70} />
        <AdBelt images={SHOWCASE_ROWS[1]} seconds={85} reverse />
        <AdBelt images={SHOWCASE_ROWS[2]} seconds={60} />
      </section>

      <section className="mx-auto w-full max-w-5xl px-4 py-16">
        <h2 className="mb-6 text-center text-2xl font-bold">세 단계면 끝나요</h2>
        <ol className="grid gap-4 sm:grid-cols-3">
          {STEPS.map((s) => (
            <li key={s.n} className="rounded-2xl border border-line bg-surface p-5">
              <span className="flex h-7 w-7 items-center justify-center rounded-full bg-ink text-sm font-bold text-white">{s.n}</span>
              <p className="mt-3 font-bold">{s.title}</p>
              <p className="mt-1 text-sm text-muted">{s.body}</p>
            </li>
          ))}
        </ol>
        <div className="mt-10 grid gap-4 sm:grid-cols-3">
          {POINTS.map((p) => (
            <div key={p.title} className="rounded-2xl bg-surface p-5">
              <p className="font-bold">{p.title}</p>
              <p className="mt-1 text-sm text-muted">{p.body}</p>
            </div>
          ))}
        </div>
      </section>

      <section className="border-t border-line bg-surface">
        <div className="mx-auto flex w-full max-w-5xl flex-col items-center gap-4 px-4 py-14 text-center">
          <p className="text-xl font-bold">첫 광고, 지금 만들어 보세요</p>
          <Link
            href={start}
            className={cx("rounded-xl bg-accent px-5 py-3 text-[15px] font-semibold text-accent-ink hover:brightness-95")}
          >
            {session ? "광고 만들기" : "무료로 시작하기"}
          </Link>
          <p className="text-xs text-muted">검수는 실수를 줄이는 도구이지 법률 자문이 아니에요. 최종 게시 책임은 사용자에게 있어요.</p>
        </div>
      </section>
    </div>
  );
}
