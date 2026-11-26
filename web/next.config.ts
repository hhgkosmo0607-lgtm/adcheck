import type { NextConfig } from "next";

const nextConfig: NextConfig = {
  // 같은 와이파이의 폰에서 개발 서버를 열 때 (개발 모드에서만 쓰이는 설정)
  allowedDevOrigins: ["192.168.*.*", "10.*.*.*"],
};

export default nextConfig;
