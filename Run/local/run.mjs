#!/usr/bin/env node
// AdCheck 로컬 실행 코드 (내 컴퓨터에서). 백엔드·화면을 띄우고, 테스트·타입 생성·문서 검사를 돌린다.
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
const MOBILE = join(ROOT, "mobile");
const HOME = process.env.HOME || process.env.USERPROFILE || "";
const WIN = process.platform === "win32";
const GRADLEW = WIN ? join(BACKEND, "gradlew.bat") : "./gradlew";
const NPM = WIN ? "npm.cmd" : "npm";
const NPX = WIN ? "npx.cmd" : "npx";
const PYTHON = WIN ? "python" : "python3";
/** 문서 검사는 tools/docs/.venv 가 있으면 그것으로 (openpyxl 필요, tools/docs/README.md) */
const VENV_PYTHON = join(ROOT, "tools", "docs", ".venv", WIN ? "Scripts" : "bin", WIN ? "python.exe" : "python");
const DOCS_PYTHON = existsSync(VENV_PYTHON) ? VENV_PYTHON : PYTHON;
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

/** 설정 파일의 값 하나 (기본 backend/.env: ngrok 주소·토큰, web/.env.local: 앱에 넘길 Supabase 주소·공개 키). 값은 화면에 내지 않는다 */
function envValue(name, file = join(BACKEND, ".env")) {
  if (!existsSync(file)) return "";
  const line = readFileSync(file, "utf8").split(/\r?\n/).find((l) => l.startsWith(`${name}=`));
  return line ? line.slice(name.length + 1).trim().replace(/^["']|["']$/g, "") : "";
}

const children = [];

/** 명령 하나를 띄운다. 끝날 때까지 기다리는 Promise 를 돌려준다 (종료 코드). shown: 화면에 보일 인자 (값을 가릴 때) */
function start(name, cmd, args, cwd, env = {}, shown = args) {
  console.log(`▶ ${name}: ${cmd} ${shown.join(" ")}`);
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

/** PATH 에 있으면 그 이름, 없으면 흔히 설치되는 자리에서 찾는다 */
function findTool(name, places) {
  if (spawnSync(name, ["--version"], { stdio: "ignore", shell: WIN }).status === 0) return name;
  return places.find((p) => p && existsSync(p)) ?? null;
}

/** 지금 8080 서버가 개발 서버(가짜 로그인)인지 실제 연결 서버(Supabase 로그인)인지. 개발 로그인 주소에 GET 을 보내 본다: 있으면 405, 없으면 404 */
async function serverMode() {
  try {
    const r = await fetch(`http://localhost:${PORTS.backend}/api/public/dev/login`);
    return r.status === 404 ? "real" : "dev";
  } catch {
    return null;
  }
}

/**
 * 연결된 폰·에뮬레이터에서 앱을 띄운다. 서버 종류에 맞춰 로그인을 고른다:
 * 실제 연결 서버면 web/.env.local 의 Supabase 주소·공개 키를 앱에 넘기고(웹과 같은 로그인), 개발 서버면 넘기지 않는다(이메일만으로 로그인).
 * 폰의 localhost:8080 을 이 컴퓨터 서버로 잇는 adb reverse 도 기기마다 한다. -- 뒤 인자는 flutter run 에 그대로 (예: -- -d 기기이름)
 */
async function mobile() {
  const flutter = findTool(WIN ? "flutter.bat" : "flutter", [
    join(HOME, "development", "flutter", "bin", WIN ? "flutter.bat" : "flutter"),
    WIN ? "C:\\dev\\flutter\\bin\\flutter.bat" : null,
  ]);
  const sdks = [process.env.ANDROID_HOME, process.env.ANDROID_SDK_ROOT, join(HOME, "Library", "Android", "sdk"),
    "/opt/homebrew/share/android-commandlinetools", process.env.LOCALAPPDATA && join(process.env.LOCALAPPDATA, "Android", "Sdk")];
  const adb = findTool(WIN ? "adb.exe" : "adb", sdks.filter(Boolean).map((d) => join(d, "platform-tools", WIN ? "adb.exe" : "adb")));
  if (!flutter) return console.error("✖ Flutter를 찾지 못했습니다. docs/guides/team-mobile.md 의 설치 표를 보세요"), 1;
  if (!adb) return console.error("✖ adb를 찾지 못했습니다. Android SDK의 platform-tools 를 PATH에 넣으세요 (docs/guides/team-mobile.md)"), 1;

  const mode = await serverMode();
  if (!mode) return console.error(`✖ 서버(포트 ${PORTS.backend})가 꺼져 있습니다. 먼저 서버를 켜세요: npm run backend (개발) 또는 npm run real (실제 연결)`), 1;

  const devices = (spawnSync(adb, ["devices"], { encoding: "utf8" }).stdout ?? "").split(/\r?\n/).slice(1)
    .map((l) => l.trim().split(/\s+/)).filter(([id, state]) => id && state === "device").map(([id]) => id);
  if (!devices.length) return console.error("✖ 연결된 폰·에뮬레이터가 없습니다. 폰은 USB 디버깅을 켜고 허용, 에뮬레이터는 먼저 켜세요 (adb devices 로 확인)"), 1;
  for (const id of devices) spawnSync(adb, ["-s", id, "reverse", `tcp:${PORTS.backend}`, `tcp:${PORTS.backend}`], { stdio: "ignore" });
  console.log(`  기기 ${devices.length}대의 localhost:${PORTS.backend} 를 이 컴퓨터 서버로 이었습니다: ${devices.join(", ")}`);

  const defines = [];
  if (mode === "real") {
    const file = join(FRONTEND, ".env.local");
    const url = envValue("NEXT_PUBLIC_SUPABASE_URL", file);
    const key = envValue("NEXT_PUBLIC_SUPABASE_ANON_KEY", file);
    if (!url || !key) return console.error("✖ 실제 연결 서버인데 web/.env.local 에 NEXT_PUBLIC_SUPABASE_URL·NEXT_PUBLIC_SUPABASE_ANON_KEY 가 없습니다 (docs/guides/team-setup.md)"), 1;
    defines.push(`--dart-define=SUPABASE_URL=${url}`, `--dart-define=SUPABASE_ANON_KEY=${key}`);
    console.log("  실제 연결 서버입니다 → 앱도 Supabase 로그인 (web/.env.local 값)");
    // npm run real 이 띄운 공개 주소(ngrok)가 있으면 앱이 그 주소로 서버를 찾게 한다 → 설치 뒤에는 USB 선 없이 와이파이·LTE로 붙는다
    const domain = envValue("NGROK_DOMAIN");
    const tunnelUp = domain && (await fetch(`https://${domain}/v3/api-docs`).then((r) => r.ok, () => false));
    if (tunnelUp) {
      defines.push(`--dart-define=API_URL=https://${domain}`);
      console.log("  공개 주소(ngrok)로 연결합니다 → 설치 뒤에는 USB 선을 빼도 됩니다 (이 컴퓨터와 서버가 켜져 있는 동안)");
    } else console.log("  공개 주소(ngrok)가 꺼져 있어 USB 선(adb reverse)으로 연결합니다");
  } else console.log("  개발 서버입니다 → 앱은 이메일만으로 로그인");
  const args = ["run", ...defines, ...passthrough];
  return start("앱", flutter, args, MOBILE, {}, args.map((a) => a.startsWith("--dart-define=SUPABASE_ANON_KEY=") ? "--dart-define=SUPABASE_ANON_KEY=(web/.env.local)" : a));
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
  mobile: { about: "연결된 폰·에뮬레이터에서 앱 실행. 서버 종류에 맞춰 로그인 자동(실제 연결이면 web/.env.local 의 Supabase). 예: mobile -- -d 기기이름", run: mobile },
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
    about: "백엔드 규격 → OpenAPI → 웹 타입 (web/src/api) → 앱 타입 (mobile/lib/api)",
    run: async () => {
      if ((await start("OpenAPI 내보내기", GRADLEW, ["exportOpenApi", "-q", "--console=plain"], BACKEND)) !== 0) return 1;
      if ((await installIfNeeded()) !== 0) return 1;
      if ((await start("웹 타입 생성", NPX, ["openapi-typescript", "src/api/openapi.json", "-o", "src/api/schema.d.ts"], FRONTEND)) !== 0) return 1;
      return start("앱 타입 생성", PYTHON, [join("tools", "dart-api", "gen.py")], ROOT);
    },
  },
  "api-check": {
    about: "API 규격이 그대로인지: 백엔드에서 OpenAPI를 다시 뽑아 web/src/api/openapi.json과 비교 (다르면 실패)",
    run: async () => {
      if ((await start("OpenAPI 내보내기", GRADLEW, ["exportOpenApi", "-q", "--console=plain"], BACKEND)) !== 0) return 1;
      return start("API 규격 비교", "git", ["diff", "--exit-code", "--stat", "--", "web/src/api/openapi.json"], ROOT);
    },
  },
  docs: {
    about: "설명 문서·정의서 자동 검사 (README에 빠진 파일·깨진 링크). 예: docs -- --mark-reviewed",
    run: () => start("문서 검사", DOCS_PYTHON, [join("tools", "docs", "check_docs.py"), ...passthrough], ROOT),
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
