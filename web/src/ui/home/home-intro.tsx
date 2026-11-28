"use client";

import { useAuth } from "@/application/auth/auth-provider";
import { AdBelt } from "@/ui/home/ad-belt";
import { SHOWCASE_ROWS } from "@/domain/home/showcase";
import { APP_NAME } from "@/domain/shared/navigation";
import { SiteHeader } from "@/ui/shared/site-header";
import { Chip, LinkButton } from "@/ui/shared";

const STEPS = [
  { title: "제품 자료를 올려요", body: "사실과 근거, 상세 정보, 사진 몇 장이면 돼요." },
  { title: "자료에 있는 사실만으로 만들어요", body: "인스타 광고, 블로그 글, 쇼핑몰 상세페이지. 자료에 없는 내용은 쓰지 않아요." },
  { title: "검수를 통과하면 내보내요", body: "자료와 다른 숫자, 근거 없는 표현을 찾아서 고칠 곳을 알려 줘요." },
];

/** 검수표가 실제로 잡는 것의 예시 (가상의 문장) */
const CHECKS = [
  { tone: "bad", label: "고쳐야 함", rule: "자료와 다른 숫자", text: "“용량은 350ml예요”", note: "자료에는 500ml예요" },
  { tone: "bad", label: "고쳐야 함", rule: "근거 없는 최고·비교 표현", text: "“업계 최고의 보온력”", note: "근거가 자료에 없어요" },
  { tone: "ok", label: "통과", rule: "근거 1과 일치", text: "“무게는 320g이에요”", note: "자료와 같아요" },
] as const;

/** 소개 화면(`/`). 로그인 여부와 상관없이 볼 수 있다. 왼쪽 메뉴는 로그인 뒤에만 있다. */
export default function HomeIntro() {
  const { session } = useAuth();
  const start = session ? "/home" : "/login";
  const startLabel = session ? "내 작업으로 가기" : "무료로 시작하기";

  return (
    <div className="flex flex-1 flex-col">
      <SiteHeader />

      <section className="mx-auto grid w-full max-w-5xl gap-10 px-4 pt-12 pb-14 sm:px-6 sm:pt-20 lg:grid-cols-[1.1fr_1fr] lg:items-center">
        <div>
          <h1 className="text-[32px] leading-[1.2] font-extrabold tracking-tight sm:text-5xl sm:leading-[1.15]">
            자료에 있는 사실만으로
            <br />
            광고를 만들어요
          </h1>
          <p className="mt-5 max-w-md text-[17px] leading-relaxed text-muted">
            제품 자료를 올리면 인스타 광고, 블로그 글, 상세페이지를 만들어요. 자료와 다른 숫자나 근거 없는 표현은 내보내기 전에 걸러요.
          </p>
          <div className="mt-8">
            <LinkButton href={start} className="px-6">{startLabel}</LinkButton>
          </div>
        </div>

        {/* 검수표 예시: 이 서비스가 하는 일을 그대로 보여 준다 */}
        <div className="rounded-2xl border border-line bg-surface" aria-label="검수표 예시">
          <p className="border-b border-line px-5 py-3 text-sm font-semibold">검수표 <span className="font-normal text-muted">예시</span></p>
          <ul className="divide-y divide-line">
            {CHECKS.map((c) => (
              <li key={c.text} className="flex items-start gap-3 px-5 py-4">
                <span className="mt-0.5 shrink-0"><Chip tone={c.tone}>{c.label}</Chip></span>
                <span className="min-w-0 text-sm">
                  <span className="block font-semibold">{c.rule}</span>
                  <span className="mt-0.5 block text-muted">{c.text} · {c.note}</span>
                </span>
              </li>
            ))}
          </ul>
          <p className="border-t border-line bg-wash px-5 py-3 text-sm text-muted">고쳐야 할 곳을 모두 고치면 내보낼 수 있어요.</p>
        </div>
      </section>

      <section className="border-y border-line bg-wash">
        <div className="mx-auto w-full max-w-5xl px-4 py-14 sm:px-6">
          <h2 className="text-2xl font-bold tracking-tight">이렇게 써요</h2>
          <ol className="mt-6 grid gap-8 sm:grid-cols-3">
            {STEPS.map((s, i) => (
              <li key={s.title}>
                <span className="text-sm font-bold text-accent">{i + 1}단계</span>
                <p className="mt-1.5 text-lg font-bold">{s.title}</p>
                <p className="mt-1.5 text-[15px] leading-relaxed text-muted">{s.body}</p>
              </li>
            ))}
          </ol>
        </div>
      </section>

      {/* 광고 띠: 시험으로 만든 예시 광고 (domain/home/showcase.ts). 실제 결과물로 오해하지 않게 예시라고 밝힌다 */}
      <section className="space-y-4 py-14" aria-label={`${APP_NAME}로 만든 예시 광고 (가상 브랜드)`}>
        <div className="mx-auto w-full max-w-5xl px-4 sm:px-6">
          <h2 className="text-2xl font-bold tracking-tight">인스타 광고는 이런 모습이에요</h2>
          <p className="mt-1.5 text-sm text-muted">예시 광고 · 가상 브랜드</p>
        </div>
        <AdBelt images={SHOWCASE_ROWS[0]} seconds={70} />
        <AdBelt images={SHOWCASE_ROWS[1]} seconds={85} reverse />
      </section>

      <section className="border-t border-line">
        <div className="mx-auto flex w-full max-w-5xl flex-col items-start gap-4 px-4 py-14 sm:px-6">
          <p className="text-2xl font-bold tracking-tight">첫 광고를 만들어 보세요</p>
          <LinkButton href={start} variant="secondary" className="px-6">{startLabel}</LinkButton>
          <p className="text-xs text-muted">검수는 실수를 줄이는 도구이지 법률 자문이 아니에요. 내보낸 광고의 책임은 사용자에게 있어요.</p>
        </div>
      </section>
    </div>
  );
}
