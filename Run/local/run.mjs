#!/usr/bin/env node
// AdCheck 로컬 실행 코드 (내 컴퓨터에서). 백엔드·화면을 띄우고, 테스트·웹 타입 생성을 돌린다.
// Windows·macOS·Linux 에서 같은 명령으로 돈다 (Node 만 있으면 된다).
//
//   node Run/local/run.mjs <명령> [--safe] [-- 뒤는 그대로 넘김]
//
// 명령과 옵션 설명은 Run/local/README.md, 또는 `node Run/local/run.mjs help`.
import { spawn, spawnSync } from "node:child_process";
import { existsSync, readFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";

const ROOT = join(dirname(fileURLToPath(import.meta.url)), "..", "..");
const BACKEND = join(ROOT, "backend");
const FRONTEND = join(ROOT, "web");
const WIN = process.platform === "win32";
const GRADLEW = WIN ? join(BACKEND, "gradlew.bat") : "./gradlew";
const NPM = WIN ? "npm.cmd" : "npm";
const NPX = WIN ? "npx.cmd" : "npx";
/** 내가 쓰는 포트: 백엔드, 화면, 개발용 내장 DB */
const PORTS = { backend: 8080, frontend: 3000, db: 54329 };

const argv = process.argv.slice(2);
const split = argv.indexOf("--");
const own = split < 0 ? argv : argv.slice(0, split);
const passthrough = split < 0 ? [] : argv.slice(split + 1);
const command = own.find((a) => !a.startsWith("--")) ?? "help";
const safe = own.includes("--safe");
const open = own.includes("--open");

/**
 * --safe: 바깥 서비스에 닿지 않게 띄운다.
 * backend/.env·local.properties·web/.env.local 에 실제 Supabase·AI 설정이 있어도 아래 값이 이긴다 (환경 변수가 설정 파일보다 먼저다).
 * AI 키를 비우면 개발 서버(bootTestRun)가 가짜 AI(DemoLlmClient)로 뜬다.
 * (`ADCHECK_…` 이름은 local.properties 의 `adcheck.…` 값까지 이긴다)
 */
const SAFE_BACKEND = {
  FAL_KEY: "",
  OPENROUTER_API_KEY: "",
  GEMINI_API_KEY: "",
  ADCHECK_STORAGE_TYPE: "local",
  ADCHECK_PUBLIC_BASE_URL: `http://localhost:${PORTS.backend}`,
  ADCHECK_BROWSER_BASE_URL: `http://localhost:${PORTS.backend}`,
};
const SAFE_FRONTEND = {
  NEXT_PUBLIC_SUPABASE_URL: "",
  NEXT_PUBLIC_SUPABASE_ANON_KEY: "",
  NEXT_PUBLIC_API_URL: `http://localhost:${PORTS.backend}`,
};

/**
 * real: 실제 연결로 띄운다. backend/.env·local.properties·web/.env.local 그대로 (실제 DB·Supabase 로그인·실제 AI·인스타).
 * 백엔드는 bootTestRun(내장 DB·가짜 로그인) 대신 bootRun. AI 공급자를 안 정했으면 Gemini.
 */
const REAL_BACKEND = { LLM_PROVIDER: process.env.LLM_PROVIDER || "gemini" };

/** backend/.env에서 ngrok 주소·토큰을 읽는다. 값은 화면에 내지 않는다 */
function envValue(name) {
  const file = join(BACKEND, ".env");
  if (!existsSync(file)) return "";
  const line = readFileSync(file, "utf8").split(/\r?\n/).find((l) => l.startsWith(`${name}=`));
  return line ? line.slice(name.length + 1).trim().replace(/^["']|["']$/g, "") : "";
}

const children = [];

/** 명령 하나를 띄운다. 끝날 때까지 기다리는 Promise 를 돌려준다 (종료 코드) */
function start(name, cmd, args, cwd, env = {}) {
  console.log(`▶ ${name}: ${cmd} ${args.join(" ")}`);
  const options = { cwd, env: { ...process.env, ...env }, stdio: "inherit" };
  // Windows 의 .bat·.cmd 는 셸을 거쳐야 실행된다: 인자를 따옴표로 감싼 한 줄로 넘긴다.
  // 그 밖에서는 프로세스 묶음을 따로 만들어, 끌 때 자식까지 한 번에 끈다
  const child = WIN
    ? spawn([cmd, ...args].map(quote).join(" "), { ...options, shell: true })
    : spawn(cmd, args, { ...options, detached: true });
  children.push(child);
  return new Promise((resolve) => {
    child.on("exit", (code) => resolve(code ?? 1));
    child.on("error", (err) => {
      console.error(`✖ ${name}: 실행하지 못했습니다 (${err.message})`);
      resolve(1);
    });
  });
}

/** 셸에 넘길 인자 하나. 빈칸·특수 문자가 있으면 큰따옴표로 감싼다 */
function quote(arg) {
  return /^[\w.:\/=@-]+$/.test(arg) ? arg : `"${String(arg).replace(/"/g, '\\"')}"`;
}

/** 띄운 프로세스와 그 자식(Gradle 이 띄운 서버 등)까지 끈다 */
function killTree(pid) {
  if (!pid) return;
  if (WIN) spawnSync("taskkill", ["/PID", String(pid), "/T", "/F"], { stdio: "ignore" });
  else {
    try {
      process.kill(-pid, "SIGTERM");
    } catch {
      try {
        process.kill(pid, "SIGTERM");
      } catch {
        // 이미 끝남
      }
    }
  }
}

/** 이 포트를 듣고 있는 프로세스 번호들 */
function pidsOn(port) {
  if (WIN) {
    const out = spawnSync("netstat", ["-ano"], { encoding: "utf8" }).stdout ?? "";
    return [...new Set(out.split(/\r?\n/).filter((l) => l.includes(`:${port} `) && l.includes("LISTENING")).map((l) => l.trim().split(/\s+/).pop()))];
  }
  const out = spawnSync("lsof", ["-ti", `tcp:${port}`, "-sTCP:LISTEN"], { encoding: "utf8" }).stdout ?? "";
  return out.split(/\s+/).filter(Boolean);
}

function stop() {
  let stopped = 0;
  for (const [name, port] of Object.entries(PORTS)) {
    for (const pid of pidsOn(port)) {
      killTree(Number(pid));
      console.log(`■ ${name} (포트 ${port}, 프로세스 ${pid}) 끔`);
      stopped++;
    }
  }
  if (!stopped) console.log("켜져 있는 것이 없습니다.");
  return 0;
}

/** 포트가 이미 쓰이고 있으면 알려 주고 멈춘다 (같은 서버를 두 번 띄우지 않게) */
function requireFree(...names) {
  const busy = names.filter((n) => pidsOn(PORTS[n]).length);
  if (!busy.length) return true;
  console.error(`✖ 이미 켜져 있습니다: ${busy.map((n) => `${n}(포트 ${PORTS[n]})`).join(", ")}. 먼저 끄세요: node Run/local/run.mjs stop`);
  return false;
}

function installIfNeeded() {
  if (existsSync(join(FRONTEND, "node_modules"))) return Promise.resolve(0);
  console.log("화면 패키지가 없어서 먼저 설치합니다 (처음 한 번).");
  return start("화면 설치", NPM, ["ci"], FRONTEND);
}

const backend = () => start("백엔드", GRADLEW, ["bootTestRun", "--console=plain", ...passthrough], BACKEND, safe ? SAFE_BACKEND : {});
const realBackend = () => start("백엔드 (실제 연결)", GRADLEW, ["bootRun", "--console=plain", ...passthrough], BACKEND, REAL_BACKEND);

/** 인스타가 카드 이미지를 가져갈 공개 주소 (ngrok). 이미 켜져 있거나 설정이 없으면 건너뛴다. 꺼져도 나머지는 계속 */
function tunnel() {
  const forever = new Promise(() => {});
  const domain = envValue("NGROK_DOMAIN");
  if (!domain) {
    console.log("  NGROK_DOMAIN이 없어 공개 주소(ngrok)는 띄우지 않습니다. 인스타 게시는 공개 주소가 있어야 됩니다.");
    return forever;
  }
  const running = WIN
    ? (spawnSync("tasklist", ["/FI", "IMAGENAME eq ngrok.exe"], { encoding: "utf8" }).stdout ?? "").includes("ngrok.exe")
    : spawnSync("pgrep", ["-f", "ngrok http"]).status === 0;
  if (running) {
    console.log("  ngrok이 이미 켜져 있어 그대로 씁니다.");
    return forever;
  }
  const token = envValue("NGROK_AUTHTOKEN");
  return start("공개 주소 (ngrok)", WIN ? "ngrok.exe" : "ngrok", ["http", `--url=${domain}`, String(PORTS.backend), "--log=stdout", "--log-level=warn"], ROOT, token ? { NGROK_AUTHTOKEN: token } : {})
    .then((code) => {
      console.log(`  ngrok이 꺼졌습니다 (코드 ${code}). 인스타 게시만 안 되고 나머지는 계속 씁니다.`);
      return forever;
    });
}

const frontend = async () => ((await installIfNeeded()) === 0 ? start("화면", NPM, ["run", "dev", ...passthrough], FRONTEND, safe ? SAFE_FRONTEND : {}) : 1);

/** 화면과 백엔드가 둘 다 응답하면 브라우저를 연다 (--open). 5분 안에 안 뜨면 그만둔다 */
async function openWhenReady() {
  const urls = [`http://localhost:${PORTS.backend}/v3/api-docs`, `http://localhost:${PORTS.frontend}/login`];
  for (let i = 0; i < 150 && !closing; i++) {
    const up = await Promise.all(urls.map((u) => fetch(u).then((r) => r.ok, () => false)));
    if (up.every(Boolean)) {
      const page = `http://localhost:${PORTS.frontend}`;
      console.log(`
✔ 준비됐습니다. 브라우저를 엽니다: ${page}
  끄려면 이 창에서 Ctrl+C 를 누르거나 창을 닫고 stop 을 실행하세요.
`);
      const [cmd, args] = WIN ? ["cmd", ["/c", "start", "", page]] : process.platform === "darwin" ? ["open", [page]] : ["xdg-open", [page]];
      spawn(cmd, args, { stdio: "ignore", detached: true }).on("error", () => console.log(`  브라우저를 열지 못했습니다. 직접 여세요: ${page}`));
      return;
    }
    await new Promise((r) => setTimeout(r, 2000));
  }
}

const COMMANDS = {
  backend: { about: "백엔드 개발 서버 (내장 DB·가짜 로그인, http://localhost:8080)", run: () => (requireFree("backend", "db") ? backend() : 1) },
  frontend: { about: "화면 개발 서버 (http://localhost:3000)", run: () => (requireFree("frontend") ? frontend() : 1) },
  dev: {
    about: "백엔드와 화면을 함께 띄운다. 하나가 꺼지면 나머지도 끈다",
    run: async () => {
      if (!requireFree("backend", "db", "frontend")) return 1;
      if (open) void openWhenReady();
      const code = await Promise.race([backend(), frontend()]);
      shutdown();
      return code;
    },
  },
  real: {
    about: "실제 연결로 함께 띄운다: 실제 DB·Supabase 로그인·실제 AI(기본 Gemini)·인스타 공개 주소(ngrok). 비용이 든다",
    run: async () => {
      if (!requireFree("backend", "frontend")) return 1;
      if (open) void openWhenReady();
      const code = await Promise.race([realBackend(), frontend(), tunnel()]);
      shutdown();
      return code;
    },
  },
  stop: { about: "켜져 있는 백엔드·화면·내장 DB를 끈다", run: stop },
  test: { about: "백엔드 테스트. 예: test -- -Prender, test -- --tests '*StorageConfigTest'", run: () => start("백엔드 테스트", GRADLEW, ["test", "--console=plain", ...passthrough], BACKEND) },
  check: {
    about: "올리기 전 확인: 백엔드 테스트 → 화면 린트 → 화면 빌드",
    run: async () => {
      if ((await start("백엔드 테스트", GRADLEW, ["test", "--console=plain"], BACKEND)) !== 0) return 1;
      if ((await installIfNeeded()) !== 0) return 1;
      if ((await start("화면 린트", NPM, ["run", "lint"], FRONTEND)) !== 0) return 1;
      // 확인만 하는 빌드라 운영 값(Supabase·API 주소) 검사를 넘긴다 (web/build-env.ts). 배포 빌드는 docs/deploy.md
      return start("화면 빌드", NPM, ["run", "build"], FRONTEND, { ADCHECK_BUILD_CHECK_ONLY: "1" });
    },
  },
  "gen-api": {
    about: "백엔드 규격 → OpenAPI → 웹 타입 (web/src/api)",
    run: async () => {
      if ((await start("OpenAPI 내보내기", GRADLEW, ["exportOpenApi", "-q", "--console=plain"], BACKEND)) !== 0) return 1;
      if ((await installIfNeeded()) !== 0) return 1;
      return start("웹 타입 생성", NPX, ["openapi-typescript", "src/api/openapi.json", "-o", "src/api/schema.d.ts"], FRONTEND);
    },
  },
  "api-check": {
    about: "API 규격이 그대로인지: 백엔드에서 OpenAPI를 다시 뽑아 web/src/api/openapi.json과 비교 (다르면 실패)",
    run: async () => {
      if ((await start("OpenAPI 내보내기", GRADLEW, ["exportOpenApi", "-q", "--console=plain"], BACKEND)) !== 0) return 1;
      return start("API 규격 비교", "git", ["diff", "--exit-code", "--stat", "--", "web/src/api/openapi.json"], ROOT);
    },
  },
  help: { about: "이 안내", run: help },
};

function help() {
  console.log("쓰기: node Run/local/run.mjs <명령> [--safe] [-- 그대로 넘길 인자]\n");
  for (const [name, c] of Object.entries(COMMANDS)) console.log(`  ${name.padEnd(9)} ${c.about}`);
  console.log("\n  --safe    바깥 서비스에 닿지 않게 띄운다: 가짜 AI, 로컬 저장소, 가짜 로그인");
  console.log("            (backend·frontend·dev 에 쓴다. .env 에 실제 설정이 있어도 이 값이 이긴다)");
  console.log("  --open    dev·real 로 띄운 뒤 준비되면 브라우저를 자동으로 연다");
  return 0;
}

let closing = false;
function shutdown() {
  if (closing) return;
  closing = true;
  for (const c of children) killTree(c.pid);
  // Gradle 을 강제로 끄면 개발용 내장 DB가 남는다: 같이 끈다
  if (["backend", "dev"].includes(command)) for (const pid of pidsOn(PORTS.db)) killTree(Number(pid));
}
process.on("SIGINT", () => {
  shutdown();
  process.exit(130);
});
process.on("SIGTERM", () => {
  shutdown();
  process.exit(143);
});

if (!COMMANDS[command]) {
  console.error(`모르는 명령: ${command}\n`);
  help();
  process.exit(2);
}
process.exit(await COMMANDS[command].run());
