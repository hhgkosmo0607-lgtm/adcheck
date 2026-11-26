import { existsSync, readFileSync } from "node:fs";
import { CompositionPicker } from "./composition-picker";
import { describe, expect, it } from "vitest";
import { createElement } from "react";
import { renderToStaticMarkup } from "react-dom/server";
import { CreativeExampleCard } from "./creative-example-card";
import { AD_EXAMPLES, type ExampleGenre } from "@/domain/ad-create/ad-example-data";
import { CREATIVE_EXAMPLE_COPY, MIXED_EXAMPLES, type MixedExampleKind } from "@/domain/ad-create/creative-example-data";

describe("혼합형 예시", () => {
  // 이 저장소에는 앱(mobile/) 폴더가 없다. 앱 원본이 있을 때만 맞춰 본다.
  const mobileSource = new URL("../../../../mobile/lib/features/ad_create/domain/ad_example_data.dart", import.meta.url);
  it.skipIf(!existsSync(mobileSource))("네 장르의 혼합형 문구와 상세 표는 앱과 같다", () => {
    const source = readFileSync(mobileSource, "utf8");
    const block = source.split("const creativeExampleCopies = <String, dynamic>")[1].split(";\n")[0];
    const mobile = JSON.parse(block.replace(/,\s*([}\]])/g, "$1"));
    for (const genre of Object.keys(CREATIVE_EXAMPLE_COPY) as ExampleGenre[]) {
      const { detail, ...copy } = mobile[genre];
      expect({ ...copy, details: detail }).toEqual(CREATIVE_EXAMPLE_COPY[genre]);
    }
  });
  for (const genre of Object.keys(AD_EXAMPLES) as ExampleGenre[]) it(`${genre}의 구성 탭은 추천 없이 아홉 장을 표시한다`, () => {
    const html = renderToStaticMarkup(createElement(CompositionPicker, {
      genre, template: "MIXED", layout: "AUTO", onTemplateChange: () => {}, onLayoutChange: () => {},
    }));
    expect(html).not.toContain("추천");
    expect(html).toContain(CREATIVE_EXAMPLE_COPY[genre].offer.action);
    expect(html.match(/<img /g)).toHaveLength(8);
    let previous = -1;
    for (const item of MIXED_EXAMPLES) {
      const position = html.indexOf(`<p class="mt-1 text-xs">${item.name}</p>`);
      expect(position).toBeGreaterThan(previous);
      previous = position;
    }
  });
  it("서버의 혼합 순서대로 9장을 보여 준다", () => {
    expect(MIXED_EXAMPLES.map(item => item.id)).toEqual([
      "COVER", "FEATURE", "PHOTO", "INFO_FEATURE", "LIFESTYLE", "LOOK_FEATURE", "DETAILS", "REVIEW", "OFFER",
    ]);
  });
  for (const genre of Object.keys(AD_EXAMPLES) as ExampleGenre[]) it(`${genre}의 사진·정보·소개·룩북 모양`, () => {
    const render = (direction: MixedExampleKind) => renderToStaticMarkup(createElement(CreativeExampleCard, {
      direction, series: AD_EXAMPLES[genre], copy: CREATIVE_EXAMPLE_COPY[genre], alt: "가상 예시",
    }));
    const photo = render("PHOTO");
    expect(photo.match(/<img /g)).toHaveLength(1);
    expect(photo).not.toContain("<p");
    expect(photo).not.toContain(AD_EXAMPLES[genre].brand);
    const info = render("INFO_FEATURE");
    expect(info).not.toContain("<img");
    expect(info).toContain("text-center");
    expect(info).toContain(CREATIVE_EXAMPLE_COPY[genre].infoFeature.title);
    expect(info).toContain(CREATIVE_EXAMPLE_COPY[genre].infoFeature.body);
    expect(render("FEATURE")).toContain("h-[54%]");
    const look = render("LOOK_FEATURE");
    expect(look).toContain("h-full w-full");
    expect(look).toContain("linear-gradient");
    expect(look).toContain(CREATIVE_EXAMPLE_COPY[genre].lookFeature.title);
  });
});
