import type { MetadataRoute } from "next";

/**
 * 홈 화면에 추가(PWA). 폰에서 '홈 화면에 추가'하면 주소창 없이 앱처럼 열린다.
 * 로그인한 사람은 현황판으로 바로, 아니면 현황판이 로그인 화면으로 보낸다.
 */
export default function manifest(): MetadataRoute.Manifest {
  return {
    name: "Briefly · 광고 캐러셀 제작",
    short_name: "Briefly",
    description: "요청만 쓰면 인스타그램 광고 캐러셀을 만들고 바로 올려요",
    lang: "ko",
    start_url: "/home",
    scope: "/",
    display: "standalone",
    orientation: "portrait",
    background_color: "#faf8f5",
    theme_color: "#faf8f5",
    icons: [
      { src: "/icons/icon-192.png", sizes: "192x192", type: "image/png", purpose: "any" },
      { src: "/icons/icon-512.png", sizes: "512x512", type: "image/png", purpose: "any" },
      { src: "/icons/icon-maskable-512.png", sizes: "512x512", type: "image/png", purpose: "maskable" },
    ],
  };
}
