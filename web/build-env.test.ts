import { describe, expect, it } from "vitest";
import { buildEnvProblems, checkBuildEnv } from "./build-env";

const ready = {
  NEXT_PUBLIC_API_URL: "https://api.example.com",
  NEXT_PUBLIC_SUPABASE_URL: "https://abcd.supabase.co",
  NEXT_PUBLIC_SUPABASE_ANON_KEY: "anon-key-value",
};

describe("운영 빌드 설정 검사", () => {
  it("운영 값이 다 있으면 통과한다", () => {
    expect(buildEnvProblems(ready)).toEqual([]);
  });

  it("비어 있으면 가짜 로그인으로 넘어가지 않고 이름을 모두 알려 준다", () => {
    const names = buildEnvProblems({}).map((p) => p.split(":")[0]);
    expect(names).toEqual(["NEXT_PUBLIC_API_URL", "NEXT_PUBLIC_SUPABASE_URL", "NEXT_PUBLIC_SUPABASE_ANON_KEY"]);
  });

  it("localhost·내부 주소·http는 막는다", () => {
    const names = (env: Record<string, string>) => buildEnvProblems({ ...ready, ...env }).map((p) => p.split(":")[0]);
    expect(names({ NEXT_PUBLIC_API_URL: "http://localhost:8080" })).toEqual(["NEXT_PUBLIC_API_URL"]);
    expect(names({ NEXT_PUBLIC_API_URL: "https://127.0.0.1" })).toEqual(["NEXT_PUBLIC_API_URL"]);
    expect(names({ NEXT_PUBLIC_API_URL: "https://192.168.0.29:8080" })).toEqual(["NEXT_PUBLIC_API_URL"]);
    expect(names({ NEXT_PUBLIC_SUPABASE_URL: "http://abcd.supabase.co" })).toEqual(["NEXT_PUBLIC_SUPABASE_URL"]);
    expect(names({ NEXT_PUBLIC_SUPABASE_URL: "아무 글자" })).toEqual(["NEXT_PUBLIC_SUPABASE_URL"]);
  });

  it.each([
    "https://172.16.0.1", "https://172.31.255.255:8443", "https://169.254.169.254", "https://localhost.",
    "https://app.localhost.", "https://[::1]", "https://[fd12:3456::1]", "https://[fc00::1]", "https://[fe80::1]",
    "https://[::ffff:127.0.0.1]", "https://[::]", "https://0.0.0.0", "https://100.64.0.1", "https://2130706433", "https://127.1",
  ])("사설·루프백·링크 로컬 주소를 막는다: %s", (address) => {
    expect(buildEnvProblems({ ...ready, NEXT_PUBLIC_API_URL: address }).map((p) => p.split(":")[0])).toEqual(["NEXT_PUBLIC_API_URL"]);
  });

  it.each(["https://172.15.0.1", "https://172.32.0.1", "https://[2001:db8::1]", "https://localhost-shop.example.com"])(
    "공개 주소는 통과한다: %s",
    (address) => {
      expect(buildEnvProblems({ ...ready, NEXT_PUBLIC_API_URL: address })).toEqual([]);
    },
  );

  it.each([
    ["NEXT_PUBLIC_API_URL", "https://api.example.com?x=1"],
    ["NEXT_PUBLIC_API_URL", "https://api.example.com#top"],
    ["NEXT_PUBLIC_API_URL", "https://user:pw@api.example.com"],
    ["NEXT_PUBLIC_API_URL", "https://api.example.com/"],
    ["NEXT_PUBLIC_SUPABASE_URL", "https://abcdefgh.supabase.co/?x"],
  ])("뒤에 경로를 붙여 쓰는 주소는 쿼리·프래그먼트·사용자 정보·끝의 /를 막는다: %s %s", (name, address) => {
    expect(buildEnvProblems({ ...ready, [name]: address }).map((p) => p.split(":")[0])).toEqual([name]);
  });

  it("기본 주소에 경로는 된다", () => {
    expect(buildEnvProblems({ ...ready, NEXT_PUBLIC_API_URL: "https://example.com/adcheck" })).toEqual([]);
  });

  it("실패 메시지에 값은 넣지 않는다", () => {
    expect(() => checkBuildEnv({ ...ready, NEXT_PUBLIC_API_URL: "http://secret-host.local", NEXT_PUBLIC_SUPABASE_ANON_KEY: "" }))
      .toThrowError(/NEXT_PUBLIC_API_URL[\s\S]*NEXT_PUBLIC_SUPABASE_ANON_KEY/);
    try {
      checkBuildEnv({ ...ready, NEXT_PUBLIC_API_URL: "http://secret-host.local" });
    } catch (e) {
      expect(String(e)).not.toContain("secret-host");
      expect(String(e)).not.toContain("anon-key-value");
    }
  });

  it("확인용 빌드는 명시한 변수 하나로만 넘긴다", () => {
    expect(checkBuildEnv({ ADCHECK_BUILD_CHECK_ONLY: "1" })).toBe("check-only");
    expect(() => checkBuildEnv({ ADCHECK_BUILD_CHECK_ONLY: "" })).toThrowError();
    expect(() => checkBuildEnv({ ADCHECK_BUILD_CHECK_ONLY: "yes" })).toThrowError();
    expect(checkBuildEnv(ready)).toBe("production");
  });
});
