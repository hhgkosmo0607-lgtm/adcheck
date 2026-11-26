import { readdirSync } from "node:fs";
import { defineConfig, globalIgnores } from "eslint/config";
import boundaries from "eslint-plugin-boundaries";
import nextVitals from "eslint-config-next/core-web-vitals";
import nextTs from "eslint-config-next/typescript";

// 기존 참조만 파일 쌍으로 남긴다. 공통 코드를 shared로 옮기면 해당 예외를 지운다.
const existingFeatureImports = [
  [
    "src/application/auth/consent.ts",
    "src/application/account/ports.ts"
  ],
  [
    "src/infrastructure/account/account-repository.ts",
    "src/infrastructure/http/api.ts"
  ],
  [
    "src/infrastructure/auth/auth.ts",
    "src/infrastructure/http/http.ts"
  ],
  [
    "src/infrastructure/brand/brand-repository.ts",
    "src/infrastructure/auth/auth.ts"
  ],
  [
    "src/infrastructure/brand/brand-repository.ts",
    "src/infrastructure/http/http.ts"
  ],
  [
    "src/infrastructure/brand/brand-repository.ts",
    "src/infrastructure/http/api.ts"
  ],
  [
    "src/infrastructure/content/content-repository.ts",
    "src/infrastructure/http/api.ts"
  ],
  [
    "src/infrastructure/genre/genre-repository.ts",
    "src/infrastructure/http/api.ts"
  ],
  [
    "src/infrastructure/http/api.ts",
    "src/infrastructure/auth/auth.ts"
  ],
  [
    "src/infrastructure/http/repositories.test.ts",
    "src/infrastructure/brand/brand-repository.ts"
  ],
  [
    "src/infrastructure/http/repositories.test.ts",
    "src/infrastructure/product/product-repository.ts"
  ],
  [
    "src/infrastructure/http/repositories.test.ts",
    "src/infrastructure/content/content-repository.ts"
  ],
  [
    "src/infrastructure/http/repositories.test.ts",
    "src/infrastructure/account/account-repository.ts"
  ],
  [
    "src/infrastructure/page/page-repository.ts",
    "src/infrastructure/http/api.ts"
  ],
  [
    "src/infrastructure/product/product-repository.ts",
    "src/infrastructure/http/api.ts"
  ],
  [
    "src/infrastructure/request/request-repository.ts",
    "src/infrastructure/http/api.ts"
  ],
  [
    "src/ui/ad-create/new-ad-page.tsx",
    "src/ui/brand/brand-onboarding.tsx"
  ],
  [
    "src/ui/ad-create/product-materials.tsx",
    "src/ui/product/facts-picker.tsx"
  ],
  [
    "src/ui/ad-create/product-materials.tsx",
    "src/ui/product/photo-picker.tsx"
  ],
  [
    "src/ui/ad-create/product-materials.tsx",
    "src/ui/product/specs-editor.tsx"
  ],
  [
    "src/ui/ad-create/quick-ad.tsx",
    "src/ui/product/product-picker.tsx"
  ],
  [
    "src/ui/home/home-page.tsx",
    "src/ui/brand/brand-onboarding.tsx"
  ]
];

// 새 기능 폴더도 자동으로 검사한다. 실제 파일 경로를 보므로 상대 경로와 @/ 모두 적용된다.
const featurePolicies = ["domain", "application", "infrastructure", "ui"].flatMap(layer =>
  readdirSync(new URL(`./src/${layer}/`, import.meta.url), { withFileTypes: true })
    .filter(entry => entry.isDirectory())
    .map(({ name }) => ({
      from: { file: { path: `src/${layer}/${name}/**` } },
      disallow: { to: { file: { path: `src/${layer}/!(${name}|shared)/**/*` } } },
      message: "같은 계층의 다른 기능 내부를 가져오지 마세요. 공통 코드는 shared로 옮기세요.",
    })),
);

const eslintConfig = defineConfig([
  ...nextVitals,
  ...nextTs,
  {
    files: ["src/**/*.{ts,tsx}"],
    plugins: { boundaries },
    settings: {
      "import/resolver": { typescript: { project: "./tsconfig.json" } },
      "boundaries/files": [{ category: "composition", pattern: "src/app/providers.tsx" }],
      "boundaries/elements": [
        ...["domain", "application", "infrastructure", "ui", "app", "api"].map(type => ({ type, pattern: `src/${type}/**`, partialMatch: false })),
      ],
    },
    rules: {
      "boundaries/dependencies": ["error", {
        default: "disallow",
        checkInternals: true,
        policies: [
          ...Object.entries({
            domain: ["domain"], application: ["domain", "application"],
            infrastructure: ["domain", "application", "infrastructure", "api"], ui: ["ui", "application", "domain"],
            app: ["domain", "application", "ui", "app"],
            api: ["api"],
          }).map(([type, allowed]) => ({
            from: { element: { type } },
            allow: { to: { element: { types: { anyOf: allowed } } } },
          })),
          {
            from: { file: { categories: "composition" } },
            allow: { to: { element: { type: "infrastructure" } } },
          },
          // 생성 API 규격은 화면 계약이므로 타입으로만 허용한다 (CA-6 예외).
          {
            from: { element: { types: { anyOf: ["application", "ui", "app"] } } },
            dependency: { kind: "type" },
            allow: { to: { element: { type: "api" } } },
          },
          { allow: { to: { module: { origin: "external" } } } },
          ...featurePolicies,
          ...existingFeatureImports.map(([from, to]) => ({
            from: { file: { path: from } },
            allow: { to: { file: { path: to } } },
          })),
        ],
      }],
    },
  },
  {
    files: ["src/domain/**/*.{ts,tsx}"],
    rules: {
      "no-restricted-imports": ["error", { patterns: ["react", "react/*", "react-dom", "react-dom/*", "next", "next/*", "@supabase/*", "openapi-fetch"] }],
      "no-restricted-globals": ["error", "fetch", "window", "document", "Image", "localStorage", "sessionStorage"],
    },
  },
  {
    files: ["src/{app,ui}/**/*.{ts,tsx}"],
    ignores: ["src/app/providers.tsx"],
    rules: {
      "no-restricted-imports": ["error", { patterns: ["@/infrastructure", "@/infrastructure/**", "@supabase/*", "openapi-fetch"] }],
      "no-restricted-globals": ["error", "fetch", "localStorage", "sessionStorage", "navigator"],
    },
  },
  {
    files: ["src/application/**/*.{ts,tsx}"],
    rules: {
      "no-restricted-imports": ["error", { patterns: ["@supabase/*", "openapi-fetch"] }],
      "no-restricted-globals": ["error", "fetch", "localStorage", "sessionStorage", "navigator"],
    },
  },
  {
    files: ["src/{ui,application,domain}/**/*.{ts,tsx}"],
    rules: {
      "no-restricted-properties": ["error", ...["localStorage", "sessionStorage"].map(property => ({ property, message: "브라우저 저장은 infrastructure 포트를 쓰세요." }))],
      "no-restricted-syntax": ["error", {
        selector: "MemberExpression[computed=true][property.value=/^(localStorage|sessionStorage)$/]",
        message: "브라우저 저장은 infrastructure 포트를 쓰세요.",
      }],
    },
  },
  {
    // 정리한 제작 화면에 종류별 업무 판단이 다시 들어오는 것을 막는다.
    // 구성 예시·라벨의 표시 전용 분기는 이 규칙 대상에 넣지 않는다.
    files: ["src/application/ad-create/use-quick-ad.ts", "src/ui/ad-create/{composition-picker,options-picker}.tsx", "src/ui/product/photo-picker.tsx"],
    rules: {
      "no-restricted-syntax": ["error", ...["left", "right"].map(side => ({
        selector: `BinaryExpression[operator=/^(===|!==|==|!=)$/][${side}.value=/^(APP|MIXED|PHOTO_ONLY|APP_SHOWCASE)$/]`,
        message: "장르·구성별 업무 판단은 domain 정책 함수에 두세요.",
      })), {
        selector: "MemberExpression[computed=true][property.value=/^(localStorage|sessionStorage)$/]",
        message: "브라우저 저장은 infrastructure 포트를 쓰세요.",
      }],
    },
  },
  // Override default ignores of eslint-config-next.
  globalIgnores([
    // Default ignores of eslint-config-next:
    ".next/**",
    "out/**",
    "build/**",
    "next-env.d.ts",
  ]),
]);

export default eslintConfig;
