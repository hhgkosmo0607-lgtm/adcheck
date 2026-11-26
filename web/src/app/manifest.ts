import type { MetadataRoute } from "next";
import { APP_BACKGROUND_COLOR, APP_DESCRIPTION, APP_NAME, APP_THEME_COLOR } from "@/domain/shared/navigation";

/**
 * 앱으로 설치(PWA). 브라우저의 "앱으로 설치"나 폰의 '홈 화면에 추가'를 하면 주소창 없는 독립 창으로 열린다.
 * 서비스 워커는 두지 않는다 (오프라인 저장 없음).
 * 로그인한 사람은 홈으로 바로, 아니면 홈이 로그인 화면으로 보낸다.
 */
export default function manifest(): MetadataRoute.Manifest {
  return {
    name: APP_NAME,
    short_name: APP_NAME,
    description: APP_DESCRIPTION,
    lang: "ko",
    start_url: "/home",
    scope: "/",
    display: "standalone",
    background_color: APP_BACKGROUND_COLOR,
    theme_color: APP_THEME_COLOR,
    icons: [
      { src: "/icons/icon-192.png", sizes: "192x192", type: "image/png", purpose: "any" },
      { src: "/icons/icon-512.png", sizes: "512x512", type: "image/png", purpose: "any" },
      { src: "/icons/icon-maskable-512.png", sizes: "512x512", type: "image/png", purpose: "maskable" },
    ],
  };
}
