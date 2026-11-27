// 서비스 이름과 왼쪽 메뉴. 화면에 보이는 이름은 여기 한 곳에서 고친다.

export const APP_NAME = "애드체크";
export const APP_NAME_EN = "AdCheck";
export const APP_TAGLINE = "자료에 있는 사실만으로 광고를 만들고, 내보내기 전에 검수해요";
export const APP_DESCRIPTION = "자료에 있는 사실만으로 인스타 광고·블로그 글·상세페이지를 만들고, 내보내기 전에 숫자와 표현을 검수하는 도구";
/** 앱으로 설치했을 때의 주색·배경색 (globals.css의 --accent·--background와 같은 값) */
export const APP_THEME_COLOR = "#1857f0";
export const APP_BACKGROUND_COLOR = "#ffffff";

export interface NavItem {
  href: string;
  label: string;
  /** 이 메뉴에 속하는 주소의 앞부분. 하위 화면에서도 같은 메뉴가 켜진다 */
  owns: string[];
}

// 흐름 순서: 저장소에 자료를 넣고(내 저장소) → 사실을 골라 만든다(만들기) → 받은 글은 검수한다.
// 예전 주소(/new 광고 제작, /pages 글 결과, /products 제품, /requests 광고 결과)는 메뉴에서 빠졌지만 속한 메뉴를 켠다.
export const NAV: NavItem[] = [
  { href: "/home", label: "홈", owns: ["/home", "/requests"] },
  { href: "/make", label: "만들기", owns: ["/make", "/new", "/pages"] },
  { href: "/store", label: "내 저장소", owns: ["/store", "/products"] },
  { href: "/check", label: "받은 글 검수", owns: ["/check"] },
];

/** 메뉴 아래쪽: 브랜드 설정·AI 연결. 로그아웃·계정 삭제는 단추라서 사이드바가 따로 그린다 */
export const ACCOUNT_NAV: NavItem[] = [
  { href: "/shop", label: "브랜드 설정", owns: ["/shop", "/brands", "/instagram"] },
  { href: "/account/ai", label: "AI 연결", owns: ["/account/ai"] },
];

function under(pathname: string, prefix: string): boolean {
  return pathname === prefix || pathname.startsWith(`${prefix}/`);
}

/** 지금 주소가 속한 메뉴의 href (아래쪽 메뉴 포함). 어느 메뉴에도 속하지 않으면 null */
export function activeNav(pathname: string): string | null {
  const path = pathname.split(/[?#]/)[0];
  return [...NAV, ...ACCOUNT_NAV].find(item => item.owns.some(prefix => under(path, prefix)))?.href ?? null;
}
