"use client";

import { useState } from "react";
import { canExport, fileBase, imageFileName, plainText, type ExportChoice } from "@/domain/page/page";
import type { PageView } from "@/domain/page/types";
import { useRepositories } from "../repositories";
import { ApiError } from "../shared/api-error";

/** 내보내기: 복사·내려받기. 검수를 통과하지 못했거나 서버가 409를 주면 막힌 것으로 본다. */
export function usePageExport(page: PageView) {
  const { page: pages, browser } = useRepositories();
  const [busy, setBusy] = useState<string | null>(null);
  const [done, setDone] = useState<string | null>(null);
  const [error, setError] = useState<unknown>(null);
  const [refused, setRefused] = useState(false);
  const blocked = !canExport(page) || refused;

  const content = (choice: ExportChoice) => pages.export({ id: page.id, format: choice.format! }).then(r => r.content);
  const actions: Record<ExportChoice["action"], (choice: ExportChoice) => Promise<void>> = {
    COPY_TEXT: () => browser.copyText(plainText(page)),
    // 복사는 누른 순간에 시작해야 하므로 서버 응답을 기다리지 않고 약속째 넘긴다
    COPY_RICH: (choice) => browser.copyRich(content(choice), plainText(page)),
    COPY_HTML: (choice) => browser.copyText(content(choice)),
    DOWNLOAD_MD: async (choice) => browser.saveText(`${fileBase(page)}.md`, await content(choice), "text/markdown"),
    DOWNLOAD_IMAGES: async () => {
      const images = page.images ?? [];
      for (let i = 0; i < images.length; i++) await browser.saveUrl(images[i], imageFileName(page, images[i], i));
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
      if (e instanceof ApiError && e.status === 409) setRefused(true);
      else setError(e);
    } finally {
      setBusy(null);
    }
  }

  return { blocked, busy, done, error, run };
}
