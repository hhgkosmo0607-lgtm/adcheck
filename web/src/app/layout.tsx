import type { Metadata, Viewport } from "next";
import localFont from "next/font/local";
import { Providers } from "./providers";
import { APP_DESCRIPTION, APP_NAME, APP_NAME_EN } from "@/domain/shared/navigation";
import "./globals.css";

const pretendard = localFont({
  src: "./fonts/PretendardVariable.woff2",
  variable: "--font-pretendard",
  weight: "100 900",
  display: "swap",
});

export const metadata: Metadata = {
  title: { default: `${APP_NAME} ${APP_NAME_EN} · 사실만으로 만드는 광고`, template: `%s · ${APP_NAME}` },
  description: APP_DESCRIPTION,
  // 아이폰 '홈 화면에 추가' 때 앱 이름과 상태 표시줄
  appleWebApp: { title: APP_NAME, statusBarStyle: "default" },
};

export const viewport: Viewport = {
  width: "device-width",
  initialScale: 1,
  themeColor: "#ffffff",
};

export default function RootLayout({ children }: LayoutProps<"/">) {
  return (
    <html lang="ko" className={`${pretendard.variable} h-full antialiased`}>
      <body className="min-h-full flex flex-col font-sans">
        <Providers>{children}</Providers>
      </body>
    </html>
  );
}
