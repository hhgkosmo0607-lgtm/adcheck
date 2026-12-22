import type { Genre, Template } from "./types";
import { isMixed, isPhotoOnly } from "./composition";

const COVER_SCENE: Partial<Record<Genre, string>> = {
  FASHION: "입은 모습·신은 모습",
  BEAUTY: "손등·입술에 바른 모습",
  FOOD: "음식을 그릇에 담거나 한 입 크기로 나눈 모습",
  GOODS: "손에 들거나 쓰는 모습",
  APP: "실제 화면 캡처 + 폰을 든 모습",
};

/** 장르·구성·글 배치를 따라 촬영 안내를 만든다. 앱은 화면 캡처를 우선한다. */
export function photoGuide(genre: Genre | null | undefined, template: Template | null | undefined,
  textLayout: "AUTO" | "OVERLAY" | "SEPARATE") {
  if (genre === "APP") {
    return [
      template === "INFO" ? "정보 카드: 설명할 내용에 맞는 실제 화면 캡처 2~3장" : "표지: 서비스의 핵심이 보이는 메인 화면 캡처 1장",
      "기능: 서로 다른 기능 화면 2~3장. 작은 글씨도 읽히도록 선명하게 캡처해요",
      "이용 흐름: 시작부터 완료까지 보여줄 화면이 있으면 함께 올려주세요",
      "배치: 화면 캡처와 설명 글은 따로 놓아요. 캡처는 자르지 않고 전체를 보여줘요",
      "공통: 알림·개인정보·다른 앱 화면이 들어가지 않게 확인하고 직접 만든 화면만 올려주세요",
    ];
  }
  const cover = (genre && COVER_SCENE[genre]) || "제품을 들거나 쓰는 모습";
  const detail = genre === "FOOD" ? "음식의 단면과 질감, 포장에 적힌 원재료·영양정보를 가까이 2~3장"
    : genre === "BEAUTY" ? "제형·디테일: 용기·라벨·제형·발색을 가까이 2~3장"
    : null;
  const lines = template === "MIXED" ? [
    "혼합형은 AI가 카드 글에 맞는 사진을 골라요. 맨 앞 사진이 표지가 돼요",
    `표지(맨 앞): ${cover} 1장. 사진이 카드 전체를 채우니 제품이 크게 보이게 찍어요`,
    "특징: 특징마다 서로 다른 디테일 1장씩, 최대 3장",
    "생활 장면: 실제로 쓰는 모습 1장. 쓰는 모습 사진이 없으면 생활 장면 카드는 빠져요",
  ] : template === "PHOTO_ONLY" ? [
    "사진만 구성은 올린 사진이 그대로 카드가 돼요. 2~10장, 사진 순서대로 넣어요",
    `표지(맨 앞): ${cover} 1장. 아래쪽에 제품명·브랜드명이 작게 들어가니 아래를 비워 두면 좋아요`,
    "나머지: 서로 다른 각도·디테일·쓰는 장면. 글이 없으니 사진만으로 뜻이 보이게 찍어요",
  ] : template === "INFO" ? [
    "정보형은 글이 중심이에요. 표지와 제품 연결에 쓸 사진 2~3장부터 준비해요",
    `표지: ${cover} 1장 또는 주제를 보여주는 제품 사진`,
    "제품 연결: 설명한 정보와 연결되는 제품 전체 모습·디테일 1~2장",
  ] : template === "FASHION_LOOK" ? [
    "룩북형은 사진이 중심이에요. 전체 모습과 서로 다른 각도의 사진 4~6장을 권해요",
    `표지·룩: ${cover} 1~2장. ${genre === "FASHION" ? "옷 전체와 실루엣이 보이게 찍어요" : "제품 전체와 쓰는 장면이 보이게 찍어요"}`,
    detail ?? (genre === "FASHION" ? "소재·디테일: 질감과 마감, 단추·포켓 같은 부분을 가까이 2~3장" : "소재·디테일: 표면·손잡이·크기 등 제품의 특징이 보이게 가까이 2~3장"),
    "컬러·옵션: 보여줄 색이나 종류가 다르면 각각 따로 찍어요",
  ] : [
    `표지: ${cover} 1~2장. 제품이 크게 보이게 찍어요`,
    "제품 소개: 제품 전체 정면 1장, 밝고 깔끔한 배경",
    detail ?? "특징: 소재·크기·기능을 보여주는 서로 다른 디테일 2~3장",
    "사용법: 실제로 쓰는 과정을 보여주는 사진 1장 (있으면)",
  ];
  if (template === "APP_SHOWCASE") {
    lines.unshift("서비스 소개형은 문제 → 해결 → 기능 흐름이에요. 설명할 기능별 화면이나 사용 장면을 준비해요");
  }
  if (genre === "FOOD") lines.push("식품: 실제로 먹는 양과 조리 모습을 보여주세요. 포장 표시도 선명하게 찍어요");
  if (genre === "BEAUTY") lines.push("화장품: 제품·제형·발색을 보여주세요. 사용 전후 비교 사진은 올리지 않아요");
  // 사진만 구성은 글 배치가 없어 배치 안내를 넣지 않는다
  // 혼합형은 카드 역할마다 배치가 정해져 있어 배치 안내를 넣지 않는다
  if (template && isMixed(template)) lines.push("혼합형: 사진끼리 밝기·색감을 맞추면 카드가 한 묶음처럼 보여요");
  else if (template && isPhotoOnly(template)) lines.push("사진만: 사진 가운데에 제품을 크게, 사진끼리 밝기·색감을 맞추면 한 묶음처럼 보여요");
  else if (textLayout === "OVERLAY") lines.push("사진 위에 글: 제품은 크게 담되 위나 옆에 글이 들어갈 여백을 남겨주세요");
  else if (textLayout === "SEPARATE") lines.push("사진과 글 따로: 제품이나 사용 장면을 사진 안에 크게 담아요. 글을 위한 빈 공간은 없어도 돼요");
  else lines.push("자동 배치: 전체 모습과 여백 있는 사진을 함께 올리면 AI가 글 위치를 고르기 좋아요");
  lines.push("공통: 자연광, 흔들림 없이, 세로(4:5)를 권해요. 직접 찍은 실제 사진만 써요");
  return lines;
}

/** 사진 목록 아래 준비 안내. 장르를 구성보다 먼저 판단한다. */
export function photoPreparation(genre: Genre | null | undefined, template: Template | null | undefined): string {
  return genre === "APP" ? "기능별 화면 캡처와 실제 사용 장면을 올려주세요." : template === "INFO" ? "표지와 제품 연결에 쓸 사진부터 준비해주세요." : "전체 모습·사용 장면·디테일을 함께 올려주세요.";
}
