import type { ReactNode } from "react";
import { cx } from "@/ui/shared";
import type { ExampleSeries } from "@/domain/ad-create/ad-example-data";
import type { CreativeExampleCopy, MixedExampleKind } from "@/domain/ad-create/creative-example-data";

/** 사진 칸 위 브랜드명: 사진을 어둡게 하지 않고 글자 그림자로 읽히게 한다 (실제 혼합형 카드와 같게) */
const TEXT_ON_PHOTO = "[text-shadow:0_1px_3px_rgb(0_0_0/0.9),0_0_12px_rgb(0_0_0/0.65)]";

/**
 * 혼합형 구성의 카드별 미리보기 한 장. 구성 예시(ad-example-cards)와 같은 만듦새로,
 * 카드마다 무엇이 주인공인지(사진·특징·장면·상세 정보 표·후기·가격) 한눈에 다르게 보이게 한다.
 * 사진 전용·소개형·정보형·룩북형 특징을 실제 혼합 순서로 보여 준다.
 */
export function CreativeExampleCard({ direction, series, copy, alt }: {
  direction: MixedExampleKind;
  series: ExampleSeries;
  copy: CreativeExampleCopy;
  alt: string;
}) {
  const [cover, scene, detail] = series.photos;
  const ink = { color: series.ink };
  switch (direction) {
    case "COVER":
      return <Frame series={series}>
        <Photo src={cover} alt={alt} className="inset-0 h-full w-full" />
        <Band series={series} />
        <Header brand={series.brand} light />
        <div className="absolute inset-x-[7%] bottom-[7%] text-white">
          <p className="text-[4.5cqw] tracking-[0.2em] opacity-90">{copy.photo.label}</p>
          <p className="mt-[3cqw] whitespace-pre-line text-[9.5cqw] font-medium leading-[1.15] tracking-tight">{copy.photo.title}</p>
        </div>
      </Frame>;
    case "PHOTO":
      return <Frame series={series}><Photo src={detail} alt={alt} className="inset-0 h-full w-full" /></Frame>;
    case "INFO_FEATURE":
      return <Frame series={series}>
        <div className="absolute inset-[8cqw] flex flex-col items-center justify-center text-center" style={ink}>
          <p className="whitespace-pre-line text-[11cqw] font-extrabold leading-tight">{copy.infoFeature.title}</p>
          <p className="mt-[8cqw] text-[5.5cqw] leading-relaxed">{copy.infoFeature.body}</p>
        </div>
      </Frame>;
    case "LOOK_FEATURE":
      return <Frame series={series}>
        <Photo src={detail} alt={alt} className="inset-0 h-full w-full" />
        <Band series={series} />
        <Header brand={series.brand} light />
        <div className="absolute inset-x-[7%] bottom-[7%] text-white">
          <p className="text-[9.5cqw] font-bold leading-tight">{copy.lookFeature.title}</p>
          <p className="mt-[4cqw] text-[5cqw] leading-snug">{copy.lookFeature.body}</p>
        </div>
      </Frame>;
    case "FEATURE":
      return <Frame series={series}>
        <Photo src={detail} alt={alt} className="inset-x-0 top-0 h-[54%] w-full" />
        <Header brand={series.brand} light />
        <div className="absolute inset-x-[8cqw] top-[58%]" style={ink}>
          <p className="text-[5cqw] font-semibold opacity-70">{copy.feature.label}</p>
          <p className="mt-[2cqw] whitespace-pre-line text-[9cqw] font-extrabold leading-[1.1] tracking-tight">{copy.feature.title}</p>
          <p className="mt-[3cqw] text-[5cqw] leading-snug opacity-80">{copy.feature.body}</p>
        </div>
        <span className="absolute bottom-[6cqw] left-[8cqw] rounded-full px-[4cqw] py-[1cqw] text-[4.5cqw] font-semibold" style={{ backgroundColor: series.ink, color: series.paper }}>{copy.feature.proof}</span>
      </Frame>;
    case "LIFESTYLE":
      return <Frame series={series}>
        <Photo src={scene} alt={alt} className="inset-0 h-full w-full" />
        <Band series={series} />
        <Header brand={series.brand} light />
        <div className="absolute inset-x-[7%] bottom-[7%] text-white">
          <p className="text-[4.5cqw] tracking-[0.2em] opacity-90">{copy.lifestyle.label}</p>
          <p className="mt-[3cqw] whitespace-pre-line text-[9.5cqw] font-bold leading-[1.15] tracking-tight">{copy.lifestyle.title}</p>
        </div>
      </Frame>;
    case "DETAILS":
      // 실제 상세 카드처럼: 위쪽 사진(어둡게 하지 않음) → 제목 → 항목·내용 표
      return <Frame series={series}>
        <Photo src={detail} alt={alt} className="inset-x-0 top-0 h-[42%] w-full" />
        <Header brand={series.brand} light />
        <div className="absolute inset-x-[8cqw] top-[46%]" style={ink}>
          <p className="whitespace-pre-line text-[8cqw] font-extrabold leading-[1.15] tracking-tight">{copy.details.title}</p>
          <div className="mt-[4cqw] overflow-hidden rounded-lg bg-white/80 text-[4.5cqw] leading-tight">
            {copy.details.rows.map(([k, v]) => <div key={k} className="grid grid-cols-[34%_1fr] border-b border-black/5 last:border-0">
              <span className="px-[4cqw] py-[1.5cqw] opacity-60">{k}</span>
              <span className="px-[4cqw] py-[1.5cqw] font-semibold">{v}</span>
            </div>)}
          </div>
        </div>
      </Frame>;
    case "REVIEW":
      return <Frame series={series} dark>
        <Photo src={scene} alt={alt} className="inset-x-0 top-0 h-[36%] w-full" />
        <Header brand={series.brand} light />
        <div className="absolute inset-x-[8cqw] top-[39%] text-white">
          <p className="font-serif text-[17cqw] leading-none opacity-60">“</p>
          <p className="-mt-[2cqw] whitespace-pre-line text-[7.5cqw] font-semibold leading-snug tracking-tight">{copy.review.quote}</p>
          <p className="mt-[6cqw] text-[4.5cqw] opacity-80">— {copy.review.source}</p>
        </div>
      </Frame>;
    case "OFFER":
      return <Frame series={series}>
        <Photo src={cover} alt={alt} className="inset-x-0 top-0 h-[60%] w-full" />
        <Header brand={series.brand} light />
        <span className="absolute right-[6cqw] top-[42%] flex h-[24cqw] w-[24cqw] items-center justify-center rounded-full text-[6.5cqw] font-extrabold text-white shadow" style={{ backgroundColor: series.ink }}>{copy.offer.badge}</span>
        <div className="absolute inset-x-[8cqw] bottom-[6cqw] leading-[1.15]" style={ink}>
          <p className="text-[5cqw] font-semibold">{copy.offer.title}</p>
          {copy.offer.regular !== copy.offer.sale && <p className="mt-[2cqw] text-[5cqw] line-through opacity-50">{copy.offer.regular}</p>}
          <p className="text-[11cqw] font-extrabold leading-tight tracking-tight">{copy.offer.sale}</p>
          <p className="mt-[2cqw] text-[4.5cqw] opacity-70">{copy.offer.terms}</p>
          <p className="mt-[2cqw] text-[5cqw] font-semibold">{copy.offer.action}</p>
        </div>
      </Frame>;
  }
}

/** dark: 글 칸이 카드의 진한 색 (후기) */
function Frame({ series, dark = false, children }: { series: ExampleSeries; dark?: boolean; children: ReactNode }) {
  return <div className="@container relative aspect-[4/5] overflow-hidden" style={{ backgroundColor: dark ? series.ink : series.paper }}>{children}</div>;
}

/** 사진을 꽉 채운 카드의 아래쪽 띠: 아래로 갈수록 카드의 진한 색. 글은 이 띠 위 아래쪽에 */
function Band({ series }: { series: ExampleSeries }) {
  return <div className="absolute inset-x-0 bottom-0 h-[38%]" style={{ background: `linear-gradient(180deg, transparent 0, ${series.ink} 12%)` }} />;
}

function Header({ brand, light = false }: { brand: string; light?: boolean }) {
  return <div className={cx("absolute inset-x-0 top-0 z-[1] flex items-center justify-between px-[8cqw] pt-[6cqw] text-[4.5cqw] font-semibold",
    light ? cx("text-white", TEXT_ON_PHOTO) : "opacity-70")}>
    <span>{brand}</span>
  </div>;
}

function Photo({ src, alt, className }: { src: string; alt: string; className: string }) {
  // eslint-disable-next-line @next/next/no-img-element -- 출처 기록이 있는 로컬 무료 실물 사진
  return <img src={src} alt={alt} loading="lazy" decoding="async" className={cx("absolute object-cover", className)} />;
}
