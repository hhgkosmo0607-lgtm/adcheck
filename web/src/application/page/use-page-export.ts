"use client";

import { useState } from "react";
import { canExport } from "@/domain/page/review";
import { type ExportChoice, fileBase, imageFileName, plainText } from "@/domain/page/export";
import type { ExportFormat, PageView } from "@/domain/page/types";
import { useRepositories } from "../repositories";
import { ApiError } from "../shared/api-error";

/** 내보내기: 복사·내려받기. 어느 것이든 서버 재검수를 먼저 거친다. 검수를 통과하지 못했거나 서버가 409를 주면 막힌 것으로 본다. */
export function usePageExport(page: PageView, onRefused?: () => void) {
  const { page: pages, browser } = useRepositories();
  const [busy, setBusy] = useState<string | null>(null);
  const [done, setDone] = useState<string | null>(null);
  const [error, setError] = useState<unknown>(null);
  // 서버가 거절한 그 글에만 막는다: 고쳐서 글이 바뀌면 다시 내보낼 수 있다
  const [refusedPage, setRefusedPage] = useState<PageView | null>(null);
  const blocked = !canExport(page) || refusedPage === page;

  // 서버가 지금 사실로 다시 검수한다. 걸리면 409로 거절한다 (네 가지 내보내기가 모두 이것을 먼저 거친다)
  const content = (format: ExportFormat) => pages.export({ id: page.id, format }).then(r => r.content);
  // 검수를 통과한 뒤 서버에서 글을 다시 읽는다: 다른 탭에서 고쳤어도 서버가 검수한 그 글을 쓴다
  const fresh = (checked: Promise<unknown>) => checked.then(() => pages.get({ id: page.id }));
  // 복사할 평문. 거절되면 이 약속도 거절된다
  const checkedPlain = (checked: Promise<unknown>) => {
    const plain = fresh(checked).then(plainText);
    plain.catch(() => {}); // 복사가 먼저 실패해도 처리 안 된 거절이 남지 않게 한다
    return plain;
  };
  const actions: Record<ExportChoice["action"], (choice: ExportChoice) => Promise<void>> = {
    // 복사는 누른 순간에 시작해야 하므로(사파리) 서버 응답을 기다리지 않고 약속째 넘긴다
    COPY_TEXT: () => browser.copyText(checkedPlain(content("md"))),
    COPY_RICH: (choice) => {
      const html = content(choice.format!);
      return browser.copyRich(html, checkedPlain(html));
    },
    COPY_HTML: (choice) => browser.copyText(content(choice.format!)),
    DOWNLOAD_MD: async (choice) => browser.saveText(`${fileBase(page)}.md`, await content(choice.format!), "text/markdown"),
    DOWNLOAD_IMAGES: async () => {
      // 이미지는 이미 그려진 파일이다: 서버 재검수를 통과했을 때만, 다시 읽은 글의 이미지를 내려받는다
      const latest = await fresh(content("html"));
      const images = latest.images ?? [];
      let failed = 0;
      for (let i = 0; i < images.length; i++) {
        try {
          await browser.saveUrl(images[i], imageFileName(latest, images[i], i));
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
