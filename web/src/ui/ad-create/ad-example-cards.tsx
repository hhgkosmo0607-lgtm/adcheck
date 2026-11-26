import { cx } from "@/ui/shared";
import type { Genre, Template } from "@/application/shared/types";
import { AD_EXAMPLES, exampleCopies, exampleGenre, type ExampleSeries } from "@/domain/ad-create/ad-example-data";
import { captionsPhotos, isPhotoOnly } from "@/domain/ad-create/composition";
import type { CreativeChoice } from "@/domain/ad-create/creative-choice";
import type { AdOptions } from "@/domain/ad-create/types";

/** 사진 위 글: 사진을 어둡게 하지 않고 글자 그림자로 읽히게 한다 (실제 카드의 글 모양과 같게) */
const TEXT_ON_PHOTO = "[text-shadow:0_1px_3px_rgb(0_0_0/0.9),0_0_12px_rgb(0_0_0/0.65)]";

/**
 * 무료 실물 사진과 미리 쓴 문구를 조합한 광고 예시. 선택 때 실제 AI를 호출하지 않는다.
 * 실제 카드와 같은 규칙: 기본(자동)은 사진 칸 위·글 칸 아래로 나누고, 표지만 사진을 꽉 채운 뒤 아래로 진해지는 띠 위에 글.
 * 룩북형은 자동이면 사진 카드 모두 사진을 꽉 채우고 아주 옅은 그늘과 글자 그림자로 글을 바로 얹는다 (색 띠·글 칸 없음).
 * '사진 위'를 고르면 사진 전체 위에 글자 그림자로. 그늘(어둡게 하기)은 마지막 구매 안내 카드에만, 글만 있는 카드는 가운데 정렬.
 */
export function AdExampleCards({ genre, template, layout, creativeChoice }: {
  genre: Genre | null;
  template: Template;
  layout: AdOptions["textLayout"];
  creativeChoice?: CreativeChoice | null;
}) {
  const kind = exampleGenre(genre, template);
  const series = AD_EXAMPLES[kind];
  if (isPhotoOnly(template)) return <PhotoOnlyExample series={series} />;
  const separate = !!creativeChoice || kind === "APP" || layout === "SEPARATE" || (layout === "AUTO" && template === "APP_SHOWCASE");
  const copies = exampleCopies(series, template);
  const fraction = creativeChoice ? (creativeChoice.layout === "COPY_FIRST" ? 45 : creativeChoice.preferences.includes("BIG_PHOTO") ? 70 : 62) : separate ? 64 : 62;
  const copyFirst = creativeChoice?.layout === "COPY_FIRST";
  return (
    <div>
      <div key={`${kind}-${template}-${layout}`} className="grid grid-cols-2 gap-3 pb-3 sm:grid-cols-3" aria-label="선택한 구성과 배치의 광고 예시">
        {copies.map((copy, i) => {
          const textOnly = template === "INFO" && i === 1;
          // 마지막 카드는 구매 안내: 사진을 어둡게 깔고 글을 얹어도 되는 유일한 카드
          const purchase = i === copies.length - 1;
          // 실제 카드처럼: 자동이면 표지만 띠 위에 글, 다른 사진 카드는 나눔. '사진 위'와 구매 안내는 사진 전체 위에 글
          const caption = !separate && !textOnly && !purchase && layout === "AUTO" && captionsPhotos(template);
          const band = !separate && !textOnly && layout !== "OVERLAY" && !purchase && !caption && i === 0;
          const overlay = !separate && !textOnly && !band && (layout === "OVERLAY" || purchase || caption);
          // 브랜드명이 사진 위에 놓이는지 (내용 우선 배치는 위쪽이 글 칸)
          const headerOnPhoto = !textOnly && (overlay || !copyFirst);
          return (
            <figure key={i} className="min-w-0">
              <div className="@container relative aspect-[4/5] overflow-hidden rounded-xl shadow-sm" style={{ backgroundColor: series.paper, color: overlay ? "#fff" : series.ink }}>
                {!textOnly && (
                  // eslint-disable-next-line @next/next/no-img-element -- 출처가 기록된 로컬 무료 사진으로 만든 정적 광고 예시
                  <img src={series.photos[i]} alt={`${series.product}의 실물 무료 사진을 사용한 가상 브랜드 광고 예시, 실제 결과물 아님`}
                    width={1100} height={1375} loading="lazy" decoding="async"
                    className={cx("absolute inset-x-0 top-0 w-full", (overlay || band) && "h-full", "object-cover")}
                    style={{ ...(!overlay && !band ? { height: `${fraction}%`, top: copyFirst ? `${100 - fraction}%` : 0 } : {}), objectPosition: kind === "BEAUTY" ? "center 65%" : "center" }} />
                )}
                {band && <div className="absolute inset-x-0 bottom-0 h-[52%]" style={{ background: `linear-gradient(180deg, transparent 0, ${series.paper} 34%)` }} />}
                {caption && <div className="absolute inset-x-0 bottom-0 h-[46%] bg-gradient-to-b from-transparent to-black/25" />}
                {overlay && purchase && <div className="absolute inset-0 bg-gradient-to-b from-transparent from-35% to-black/70" />}
                <div className={cx("absolute inset-x-0 top-0 z-[1] flex items-center justify-between px-[7.8cqw] pt-[6.2cqw] text-[4.3cqw] font-semibold", headerOnPhoto && "text-white", headerOnPhoto && TEXT_ON_PHOTO)}>
                  <span>{series.brand}</span>
                </div>
                {textOnly ? (
                  <div className="absolute inset-0 flex flex-col items-center justify-center px-[9.4cqw] text-center">
                    <span className="mb-[7.8cqw] text-[23cqw] font-light opacity-25">01</span>
                    <p className="whitespace-pre-line text-[10.2cqw] font-bold leading-[1.15] tracking-tight">{copy.title}</p>
                    <div className="my-[7.8cqw] h-px w-10 opacity-50" style={{ backgroundColor: series.ink }} />
                    <p className="text-[5.1cqw] leading-relaxed">{copy.body}</p>
                  </div>
                ) : band ? (
                  <div className="absolute inset-x-0 bottom-[9.4cqw] z-[1] px-[7.8cqw]">
                    <p className="mb-[4.7cqw] text-[3.9cqw] tracking-widest opacity-70">{copy.label}</p>
                    <p className={cx("whitespace-pre-line text-[10.5cqw] leading-[1.1] tracking-tight", template === "FASHION_LOOK" ? "font-medium" : "font-extrabold")}>{copy.title}</p>
                    <p className="mt-[4.7cqw] text-[4.7cqw] leading-relaxed opacity-90">{copy.body}</p>
                  </div>
                ) : overlay ? (
                  <div className={cx("absolute inset-x-0 z-[1] px-[7.8cqw]", TEXT_ON_PHOTO, i === 0 && !caption ? "top-[22cqw]" : "bottom-[9.4cqw]")}>
                    <p className="mb-[4.7cqw] text-[3.9cqw] tracking-widest opacity-90">{copy.label}</p>
                    <p className={cx("whitespace-pre-line text-[11.3cqw] leading-[1.1] tracking-tight", template === "FASHION_LOOK" ? "font-medium" : "font-extrabold")}>{copy.title}</p>
                    <p className="mt-[4.7cqw] text-[4.7cqw] leading-relaxed opacity-95">{copy.body}</p>
                  </div>
                ) : (
                  <div className="absolute inset-x-0 flex flex-col justify-center px-[7.8cqw] py-[4.7cqw]" style={{ height: `${100 - fraction}%`, top: copyFirst ? 0 : `${fraction}%` }}>
                    <p className="whitespace-pre-line text-[9cqw] font-bold leading-[1.1] tracking-tight">{copy.title}</p>
                    <p className="mt-2 text-[4.3cqw] leading-relaxed opacity-80">{copy.body}</p>
                  </div>
                )}
              </div>
              <figcaption className="mt-2 flex items-center justify-between text-xs text-muted">
                <span>{i === 0 ? "표지" : i === 1 ? "내용 카드" : "마무리 카드"}</span>
                <span>예시 · 가상 브랜드</span>
              </figcaption>
            </figure>
          );
        })}
      </div>
      <p className="mt-1 text-xs leading-relaxed text-muted">{series.brand}의 가상 광고 예시이며, 실제 결과는 제품에 맞춰 달라져요. 무료 실물 사진을 사용했어요.</p>
      {kind === "APP" && <p className="mt-1 text-xs text-muted">앱 예시 사진은 사용 환경을 보여주는 무료 사진으로, 모아의 실제 화면이 아니에요.</p>}
    </div>
  );
}

/** 사진만 구성 예시: 표지에 브랜드·제품명, 나머지는 글 없는 사진 */
function PhotoOnlyExample({ series }: { series: ExampleSeries }) {
  return (
    <div>
      <div className="grid grid-cols-2 gap-3 pb-3 sm:grid-cols-3" aria-label="사진만 구성의 광고 예시">
        {series.photos.map((photo, i) => (
          <figure key={i} className="min-w-0">
            <div className="@container relative aspect-[4/5] overflow-hidden rounded-xl shadow-sm" style={{ backgroundColor: series.paper }}>
              {/* eslint-disable-next-line @next/next/no-img-element -- 출처가 기록된 로컬 무료 사진으로 만든 정적 광고 예시 */}
              <img src={photo} alt={`${series.product}의 실물 무료 사진만 쓴 가상 브랜드 광고 예시, 실제 결과물 아님`}
                width={1100} height={1375} loading="lazy" decoding="async" className="absolute inset-0 h-full w-full object-cover" />
              {i === 0 && <>
                <div className={cx("absolute inset-x-[7.8cqw] bottom-[7.8cqw] text-white", TEXT_ON_PHOTO)}>
                  <p className="text-[7cqw] font-bold leading-tight">{series.product}</p>
                  <p className="mt-1 text-[4.7cqw] opacity-90">{series.brand}</p>
                </div>
              </>}
            </div>
            <figcaption className="mt-2 flex items-center justify-between text-xs text-muted">
              <span>{i === 0 ? "표지 · 브랜드·제품명" : "사진만"}</span>
              <span>예시 · 가상 브랜드</span>
            </figcaption>
          </figure>
        ))}
      </div>
      <p className="mt-1 text-xs leading-relaxed text-muted">실제로는 올린 사진 수만큼(2~10장) 만들어져요. 설명은 캡션에 들어가요.</p>
    </div>
  );
}
