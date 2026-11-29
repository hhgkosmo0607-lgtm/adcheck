import { kindLabel } from "./page";
import { blockLook, specRow } from "./sections";
import type { ExportFormat, PageBlock, PageKind, PageSection, PageView } from "./types";

// ── 내보내기 ────────────────────────────────────────────────

export const EXPORT_BLOCKED = "검수에서 실패한 항목을 고치면 내보낼 수 있어요";

export type ExportAction = "COPY_TEXT" | "COPY_RICH" | "DOWNLOAD_MD" | "DOWNLOAD_IMAGES" | "COPY_HTML";
export interface ExportChoice {
  action: ExportAction;
  label: string;
  /** 끝난 뒤 보여 줄 말 */
  done: string;
  /** 서버에서 받아 올 형식. 없으면 화면에 있는 값으로 한다 */
  format?: ExportFormat;
}
const EXPORTS: Record<PageKind, ExportChoice[]> = {
  BLOG: [
    { action: "COPY_TEXT", label: "글 복사", done: "글을 복사했어요" },
    { action: "COPY_RICH", label: "서식 포함 복사", done: "서식과 함께 복사했어요. 블로그 글쓰기 화면에 붙여 넣으세요", format: "html" },
    { action: "DOWNLOAD_MD", label: ".md 내려받기", done: ".md 파일을 내려받았어요", format: "md" },
  ],
  DETAIL: [
    { action: "DOWNLOAD_IMAGES", label: "이미지 내려받기", done: "이미지를 내려받았어요" },
    { action: "COPY_HTML", label: "HTML 복사", done: "HTML을 복사했어요. 쇼핑몰 상세 설명에 붙여 넣으세요", format: "html" },
  ],
};
export function exportChoices(kind: string): ExportChoice[] {
  return EXPORTS[kind as PageKind] ?? [];
}

function blockLine(block: PageBlock): string {
  const look = blockLook(block.type);
  if (look === "bullet") return `- ${block.text}`;
  if (look === "spec") {
    const { name, value } = specRow(block.text);
    return name ? `${name}: ${value}` : value;
  }
  return block.text;
}
function sectionText(section: PageSection): string {
  const blocks = section.blocks ?? [];
  const lines: string[] = [];
  blocks.forEach((block, i) => {
    // 목록·표 줄은 붙여 쓰고, 문단 사이는 한 줄 띄운다
    const packed = i > 0 && blockLook(block.type) !== "text" && blockLook(blocks[i - 1].type) === blockLook(block.type);
    if (i > 0 && !packed) lines.push("");
    lines.push(blockLine(block));
  });
  return [section.heading?.trim(), lines.join("\n")].filter(Boolean).join("\n\n");
}
/** "글 복사"로 넣는 서식 없는 글: 제목, 구역 제목, 문단 */
export function plainText(page: Pick<PageView, "title" | "sections">): string {
  return [page.title?.trim(), ...(page.sections ?? []).map(sectionText)].filter(Boolean).join("\n\n");
}

/** 내려받는 파일 이름에 쓸 수 없는 글자를 뺀다 */
export function fileBase(page: Pick<PageView, "title" | "kind">): string {
  const clean = (page.title ?? "").replace(/[\\/:*?"<>|\u0000-\u001f]/g, " ").replace(/\s+/g, " ").trim().slice(0, 60);
  return clean || kindLabel(page.kind);
}
/** 이미지 파일 이름: 제목-01.png. 확장자는 주소에서 읽고 모르면 png */
export function imageFileName(page: Pick<PageView, "title" | "kind">, url: string, index: number): string {
  const ext = /\.(png|jpe?g|webp)(?:[?#]|$)/i.exec(url)?.[1].toLowerCase() ?? "png";
  return `${fileBase(page)}-${String(index + 1).padStart(2, "0")}.${ext}`;
}
