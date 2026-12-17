import type { NextConfig } from "next";
import { PHASE_PRODUCTION_BUILD } from "next/constants";
import { checkBuildEnv } from "./build-env";

export default function config(phase: string): NextConfig {
  // 운영 빌드는 Supabase 값·API 주소가 비었거나 localhost면 실패한다 (build-env.ts, docs/deploy.md)
  if (phase === PHASE_PRODUCTION_BUILD && checkBuildEnv(process.env) === "check-only") {
    console.warn("⚠ ADCHECK_BUILD_CHECK_ONLY=1: 확인용 빌드입니다. 운영 값 검사를 넘겼으니 이 결과물은 배포하지 않습니다.");
  }
  return {
    // 컨테이너용: .next/standalone 에 server.js와 필요한 파일만 모은다 (web/Dockerfile)
    output: "standalone",
    // 같은 와이파이의 폰에서 개발 서버를 열 때 (개발 모드에서만 쓰이는 설정)
    allowedDevOrigins: ["192.168.*.*", "10.*.*.*"],
  };
}
