/**
 * 운영 빌드 설정 검사 (next.config.ts가 `next build` 때 부른다).
 * NEXT_PUBLIC_* 는 빌드할 때 화면 코드에 박히므로, 비어 있거나 localhost면 배포한 화면이 가짜 로그인·내 컴퓨터 주소로 돈다.
 * 그래서 운영 빌드는 이유를 말하고 실패한다. CI처럼 확인만 하는 빌드는 ADCHECK_BUILD_CHECK_ONLY=1 로 넘긴다.
 * 알릴 때는 변수 이름만 쓰고 값은 쓰지 않는다.
 */
type Env = Record<string, string | undefined>;

const IPV4 = /^\d{1,3}(\.\d{1,3}){3}$/;

/** 사설·루프백·링크 로컬·CGNAT·0.0.0.0·멀티캐스트 이상 */
function isPrivateV4(a: number, b: number): boolean {
  return a === 0 || a === 10 || a === 127 || (a === 169 && b === 254) || (a === 172 && b >= 16 && b <= 31)
    || (a === 192 && b === 168) || (a === 100 && b >= 64 && b <= 127) || a >= 224;
}

/** URL이 정규화한 IPv6 (괄호 뺀 것)를 16비트 8칸으로 펼친다 */
function ipv6Groups(literal: string): number[] | null {
  const [head, tail] = literal.includes("::") ? literal.split("::") : [literal, null];
  const parse = (part: string) => (part ? part.split(":").map((g) => parseInt(g, 16)) : []);
  const front = parse(head);
  const back = tail === null ? [] : parse(tail);
  const zeros = tail === null ? 0 : 8 - front.length - back.length;
  const groups = [...front, ...Array(Math.max(zeros, 0)).fill(0), ...back];
  return groups.length === 8 && groups.every((g) => Number.isInteger(g) && g >= 0 && g <= 0xffff) ? groups : null;
}

function isPublicV6(literal: string): boolean {
  const g = ipv6Groups(literal);
  if (!g) return false;
  if (g.slice(0, 5).every((x) => x === 0) && g[5] === 0xffff) return !isPrivateV4(g[6] >> 8, g[6] & 0xff); // ::ffff:a.b.c.d
  if (g.slice(0, 7).every((x) => x === 0)) return false; // :: 와 ::1
  if ((g[0] & 0xfe00) === 0xfc00) return false; // fc00::/7 사설
  return (g[0] & 0xffc0) !== 0xfe80; // fe80::/10 링크 로컬
}

/**
 * https이고 인터넷에서 열리는 곳인지. 서버의 PublicAddress.java와 같은 규칙:
 * localhost(끝 점 포함)·*.localhost, 사설·루프백·링크 로컬·CGNAT IPv4, IPv6 루프백·사설·링크 로컬을 막는다.
 * 2130706433·127.1 같은 줄여 쓴 숫자 주소는 URL이 a.b.c.d로 바꿔 주므로 같은 검사에 걸린다.
 */
function isPublicHttps(value: string): boolean {
  let url: URL;
  try {
    url = new URL(value);
  } catch {
    return false;
  }
  let host = url.hostname.toLowerCase();
  if (url.protocol !== "https:" || host === "") return false;
  if (host.startsWith("[")) return isPublicV6(host.slice(1, -1));
  host = host.replace(/\.+$/, "");
  if (host === "" || host === "localhost" || host.endsWith(".localhost")) return false;
  if (IPV4.test(host)) {
    const [a, b] = host.split(".").map(Number);
    return !isPrivateV4(a, b);
  }
  return !/^[0-9.]+$/.test(host);
}

/** 뒤에 경로를 붙여 쓰는 기본 주소인지 (서버 PublicAddress.isCleanBase와 같은 규칙). `${API_URL}/api/...`에 //·?가 섞이지 않게 */
function isCleanBase(value: string): boolean {
  const url = new URL(value);
  return !url.username && !url.password && !value.includes("?") && !value.includes("#") && !value.endsWith("/");
}

/** "변수 이름: 이유" 목록 */
export function buildEnvProblems(env: Env): string[] {
  const problems: string[] = [];
  for (const name of ["NEXT_PUBLIC_API_URL", "NEXT_PUBLIC_SUPABASE_URL"]) {
    const value = env[name]?.trim() ?? "";
    if (!value) problems.push(`${name}: 비어 있습니다`);
    else if (!isPublicHttps(value)) problems.push(`${name}: https이고 localhost·내부 주소가 아니어야 합니다`);
    else if (!isCleanBase(value)) problems.push(`${name}: ?·#·사용자 정보 없이, 끝에 / 없이 적어야 합니다 (경로는 됩니다)`);
  }
  if (!env.NEXT_PUBLIC_SUPABASE_ANON_KEY?.trim()) problems.push("NEXT_PUBLIC_SUPABASE_ANON_KEY: 비어 있습니다");
  return problems;
}

/** 운영 빌드면 검사하고, 문제가 있으면 던진다. @returns 어떤 빌드로 보았는지 */
export function checkBuildEnv(env: Env): "production" | "check-only" {
  if (env.ADCHECK_BUILD_CHECK_ONLY === "1") return "check-only";
  const problems = buildEnvProblems(env);
  if (problems.length > 0) {
    throw new Error(
      "운영 빌드 설정에 문제가 있어 빌드를 멈춥니다 (docs/deploy.md 환경 변수 표 참고):\n - "
        + problems.join("\n - ")
        + "\n확인만 하는 빌드(CI 등)라면 ADCHECK_BUILD_CHECK_ONLY=1 을 붙이세요. 그 결과물은 배포하지 않습니다.",
    );
  }
  return "production";
}
