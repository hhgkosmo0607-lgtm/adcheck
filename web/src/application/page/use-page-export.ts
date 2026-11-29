"use client";

import { useState } from "react";
import { canExport } from "@/domain/page/review";
import { type ExportChoice, fileBase, imageFileName, plainText } from "@/domain/page/export";
import type { PageView } from "@/domain/page/types";
import { useRepositories } from "../repositories";
import { ApiError } from "../shared/api-error";

/** 내보내기: 복사·내려받기. 검수를 통과하지 못했거나 서버가 409를 주면 막힌 것으로 본다. */
export function usePageExport(page: PageView, onRefused?: () => void) {
  const { page: pages, browser } = useRepositories();
  const [busy, setBusy] = useState<string | null>(null);
  const [done, setDone] = useState<string | null>(null);
  const [error, setError] = useState<unknown>(null);
  // 서버가 거절한 그 글에만 막는다: 고쳐서 글이 바뀌면 다시 내보낼 수 있다
  const [refusedPage, setRefusedPage] = useState<PageView | null>(null);
  const blocked = !canExport(page) || refusedPage === page;

  const content = (choice: ExportChoice) => pages.export({ id: page.id, format: choice.format! }).then(r => r.content);
  const actions: Record<ExportChoice["action"], (choice: ExportChoice) => Promise<void>> = {
    COPY_TEXT: () => browser.copyText(plainText(page)),
    // 복사는 누른 순간에 시작해야 하므로 서버 응답을 기다리지 않고 약속째 넘긴다
    COPY_RICH: (choice) => browser.copyRich(content(choice), plainText(page)),
    COPY_HTML: (choice) => browser.copyText(content(choice)),
    DOWNLOAD_MD: async (choice) => browser.saveText(`${fileBase(page)}.md`, await content(choice), "text/markdown"),
    DOWNLOAD_IMAGES: async () => {
      const images = page.images ?? [];
      let failed = 0;
      for (let i = 0; i < images.length; i++) {
        try {
          await browser.saveUrl(images[i], imageFileName(page, images[i], i));
        } catch {
          failed++;
        }
      }
      if (failed > 0) {
        const which = failed === images.length ? "이미지를" : `이미지 ${images.length}장 중 ${failed}장을`;
        throw new Error(`${which} 내려받지 못했어요. 미리보기 이미지를 길게 누르거나 마우스 오른쪽 단추로 눌러 저장해 주세요`);
      }
    },
  };

  async function run(choice: ExportChoice) {
    if (blocked || busy) return;
    setBusy(choice.action);
    setDone(null);
    setError(null);
    try {
      await actions[choice.action](choice);
      setDone(choice.done);
    } catch (e) {
      if (e instanceof ApiError && e.status === 409) {
        // 서버가 지금 사실로 다시 검수해 막았다: 새 검수 결과를 읽어 걸린 곳을 보여 준다
        setRefusedPage(page);
        setError(e);
        onRefused?.();
      } else setError(e);
    } finally {
      setBusy(null);
    }
  }

  return { blocked, busy, done, error, run };
}
