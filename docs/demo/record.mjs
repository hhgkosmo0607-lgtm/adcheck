// 애드체크 시연 녹화: 자료 한꺼번에 넣기 → 사실 확정 → 블로그·상세페이지 만들기 → 근거 보기 → 틀린 숫자 고치면 검수 실패.
// 실제 백엔드(8091)와 화면(3011)에 붙는다. 기다리는 구간은 timeline.json에 적고, 나중에 ffmpeg로 빨리 감는다 (edit.py).
// 실행: PLAYWRIGHT_FROM=<playwright가 설치된 폴더의 package.json> node docs/demo/record.mjs <영상 둘 폴더>
// 견본 자료(samples/)는 가상 브랜드 "모닝데이"의 것이다.
import { createRequire } from "node:module";
import { writeFileSync } from "node:fs";
import { join } from "node:path";

const { chromium } = createRequire(process.env.PLAYWRIGHT_FROM ?? import.meta.url)("playwright");
const DIR = process.argv[2];
const SAMPLES = new URL("./samples/", import.meta.url).pathname;
const WEB = "http://localhost:3011";
const API = "http://localhost:8091";
const EMAIL = `demo-${Date.now() % 100000}@test.local`;
const SIZE = { width: 1280, height: 800 };
const timeline = [];
let t0 = 0;
const mark = (type, label) => { timeline.push({ type, t: (Date.now() - t0) / 1000, label }); console.log(type, label, ((Date.now() - t0) / 1000).toFixed(1)); };

const CAPTION = `
  window.__cap = (text) => {
    sessionStorage.setItem("__cap", text);
    let el = document.getElementById("__cap");
    if (!el) {
      el = document.createElement("div");
      el.id = "__cap";
      el.style.cssText = "position:fixed;left:50%;bottom:22px;transform:translateX(-50%);z-index:99999;background:rgba(17,24,39,.92);color:#fff;font:600 19px/1.45 Pretendard,system-ui,sans-serif;padding:12px 22px;border-radius:12px;max-width:1080px;text-align:center;box-shadow:0 8px 24px rgba(0,0,0,.25);pointer-events:none";
      document.documentElement.appendChild(el);
    }
    el.textContent = text;
    el.style.display = text ? "block" : "none";
  };
  document.addEventListener("DOMContentLoaded", () => { const t = sessionStorage.getItem("__cap"); if (t) window.__cap(t); });
`;

async function setup(browser) {
  // 녹화하지 않는 준비: 새 계정으로 로그인하고 가상 브랜드를 만든다
  const ctx = await browser.newContext({ viewport: SIZE });
  const page = await ctx.newPage();
  await login(page);
  const brand = await page.evaluate(async ({ api }) => {
    const raw = localStorage.getItem("adcheck.dev.session") ?? sessionStorage.getItem("adcheck.dev.session");
    const { token } = JSON.parse(raw);
    const res = await fetch(`${api}/api/brands`, {
      method: "POST", headers: { "Content-Type": "application/json", Authorization: `Bearer ${token}` },
      body: JSON.stringify({ name: "모닝데이", target: "출퇴근하는 20~30대 직장인", tone: { honorific: true, emoji: false, personality: "친근함" } }),
    });
    return res.status;
  }, { api: API });
  console.log("brand", brand);
  const state = await ctx.storageState();
  await ctx.close();
  return state;
}

async function login(page) {
  await page.goto(`${WEB}/login`);
  await page.locator('input[type="email"]').fill(EMAIL);
  await page.getByRole("button", { name: "로그인", exact: true }).click();
  await page.waitForURL(u => !u.pathname.startsWith("/login"), { timeout: 30_000 });
  // 새 시험 계정은 앱의 약관 동의 화면이 먼저 나온다 (녹화하지 않는 준비 단계에서 한 번)
  const consent = page.getByRole("button", { name: "동의하고 시작하기" });
  if (await consent.waitFor({ timeout: 6_000 }).then(() => true, () => false)) {
    for (const box of await page.getByRole("checkbox").all()) {
      const label = (await box.evaluate(el => el.closest("label")?.innerText ?? "")) || "";
      if (label.includes("(필수)") && !(await box.isChecked())) await box.check();
    }
    await consent.click();
    await page.waitForTimeout(1500);
  }
}

const cap = (page, text) => page.evaluate(t => window.__cap(t), text);
const pause = ms => new Promise(r => setTimeout(r, ms));

async function waitFor(page, label, fn, timeout = 240_000) {
  mark("waitStart", label);
  await fn(timeout);
  mark("waitEnd", label);
}

async function main() {
  const browser = await chromium.launch();
  await setup(browser);
  const ctx = await browser.newContext({ viewport: SIZE, recordVideo: { dir: DIR, size: SIZE }, deviceScaleFactor: 1 });
  await ctx.addInitScript(CAPTION);
  const page = await ctx.newPage();
  t0 = Date.now();
  // 로그인 세션은 sessionStorage에 있어 녹화 문맥으로 넘어오지 않는다. 다시 로그인하고, 그 앞은 편집에서 잘라 낸다
  await login(page);
  mark("start", "login done");

  // 1. 내 저장소: 자료 한꺼번에 넣기
  await page.goto(`${WEB}/store`);
  await page.getByText("자료 한꺼번에 넣기").first().waitFor();
  await cap(page, "애드체크 — 셀러 자료에서 사실을 정리하고, 확정한 사실만으로 광고를 만들어요");
  await pause(3500);
  await cap(page, "① 가격표 엑셀과 라벨 사진을 제품 구분 없이 한꺼번에 넣어요");
  await pause(2500);
  await page.locator('input[type="file"]').first().setInputFiles([join(SAMPLES, "모닝데이_가격표.xlsx"), join(SAMPLES, "크로스백_라벨.jpg")]);
  await pause(1500);
  await cap(page, "AI가 사진의 글자를 읽고, 사실마다 어느 제품의 것인지 나눠요 (실제 Claude 호출)");
  await waitFor(page, "sort", t => page.waitForFunction(() => {
    const txt = document.body.innerText;
    return !/읽는 중|대기 중/.test(txt) && (txt.match(/나눠 넣었어요|찾지 못했어요/g) ?? []).length >= 2;
  }, null, { timeout: t, polling: 1000 }));
  await pause(1500);
  await cap(page, "없던 제품은 새로 만들고, 제품마다 사실이 ‘확정 대기’로 들어가요. 무료 배송 줄처럼 제품이 없는 말은 버려요");
  await page.mouse.wheel(0, 500);
  await pause(4500);

  // 2. 제품 화면: 사실 확정
  await page.getByRole("link", { name: /데일리 크로스백/ }).first().click();
  await page.getByText("확정 대기").first().waitFor();
  await pause(1000);
  await cap(page, "② 뽑힌 사실마다 출처(파일·위치·원문 인용)가 붙어요. 셀러가 확정한 사실만 글에 들어가요");
  await pause(4000);
  for (let i = 0; i < 12; i++) {
    const btn = page.getByRole("button", { name: "확정", exact: true }).first();
    if (!(await btn.count())) break;
    await btn.click();
    await pause(900);
    const dialog = page.getByRole("dialog");
    if (await dialog.count()) { await page.keyboard.press("Escape"); await pause(400); break; }
  }
  await cap(page, "확정 완료. 값이 다른 사실이 들어오면 나란히 보여 주고 하나를 고르게 해요");
  await pause(3000);

  // 3. 만들기: 블로그 글 + 상세페이지
  await page.getByRole("link", { name: /이 제품으로 만들기/ }).first().click().catch(async () => {
    await page.getByRole("button", { name: /이 제품으로 만들기/ }).first().click();
  });
  await page.getByText("만들 결과물").first().waitFor();
  await cap(page, "③ 넣을 사실과 결과물을 골라요. 블로그 글과 상세페이지를 함께 만들어 볼게요");
  await page.getByText("블로그 글", { exact: true }).click();
  await pause(600);
  await page.getByText("상세페이지", { exact: true }).click();
  await pause(2500);
  await page.getByRole("button", { name: "만들기", exact: true }).last().click();
  await cap(page, "Claude가 문장마다 근거 사실 번호를 달아 쓰고, 코드가 사실 잠금·규칙 검수를 해요");
  await waitFor(page, "pages", t => page.waitForFunction(() => {
    const txt = document.body.innerText;
    return !/만드는 중|쓰는 중|검수하는 중|그리는 중|기다리는 중|만들고 있어요/.test(txt) && /근거 1/.test(txt);
  }, null, { timeout: t, polling: 1500 }));
  await pause(1500);

  // 4. 결과: 근거 보기
  await cap(page, "④ 문장 옆 ‘근거’를 누르면 어떤 확정 사실로 쓴 문장인지 보여요");
  await pause(2500);
  const chip = page.getByRole("button", { name: /근거 \d+ 보기/ }).first();
  await chip.scrollIntoViewIfNeeded();
  await chip.click();
  await pause(4000);
  await page.mouse.wheel(0, 700);
  await pause(3000);

  // 5. 틀린 숫자로 고치면 검수 실패
  await cap(page, "⑤ 문장의 숫자를 확정 사실과 다르게 고쳐 볼게요 (무게 400g → 300g)");
  const weight = page.locator("article button[title='눌러서 고치기']").filter({ hasText: /400\s*g/ }).first();
  const target = (await weight.count()) ? weight : page.locator("article button[title='눌러서 고치기']").filter({ hasText: /\d/ }).first();
  await target.scrollIntoViewIfNeeded();
  await target.click();
  const box = page.getByRole("textbox", { name: "고칠 문장" });
  const old = await box.inputValue();
  const changed = /400\s*g/.test(old) ? old.replace(/400\s*g/, "300g") : old.replace(/(\d[\d,]*)/, m => String(Number(m.replace(/,/g, "")) + 7));
  await box.fill(changed);
  await pause(1500);
  await page.getByRole("button", { name: "저장하고 다시 검수" }).click();
  await waitFor(page, "recheck", t => page.waitForTimeout(6000).then(() => t));
  await cap(page, "확정 사실과 다른 숫자는 바로 실패로 잡히고, 고치기 전에는 내보낼 수 없어요");
  await pause(6000);

  // 6. 상세페이지 탭
  const detailTab = page.getByRole("tab", { name: /상세페이지/ }).or(page.getByRole("link", { name: /상세페이지/ })).first();
  if (await detailTab.count()) {
    await detailTab.click();
    await pause(1500);
    await cap(page, "상세페이지는 쇼핑몰에 올릴 긴 이미지로 그려져요");
    await page.mouse.wheel(0, 400);
    await pause(5000);
  }
  await cap(page, "애드체크 · github.com/hhgkosmo0607-lgtm/adcheck");
  await pause(3500);

  const video = page.video();
  await ctx.close();
  await browser.close();
  const path = await video.path();
  writeFileSync(join(DIR, "timeline.json"), JSON.stringify({ video: path, timeline }, null, 2));
  console.log("video", path);
}

main().catch(e => { console.error(e); process.exit(1); });
