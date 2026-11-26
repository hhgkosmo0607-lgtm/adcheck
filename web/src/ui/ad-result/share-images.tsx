"use client";

import { useEffect, useState, useSyncExternalStore } from "react";
import { useRepositories } from "@/application/repositories";
import { Button } from "@/ui/shared";
import type { ContentView } from "@/application/shared/types";

const noSubscribe = () => () => {};

/**
 * 카드 이미지를 폰의 공유 시트로 보낸다: '사진에 저장'으로 사진 보관함에 넣거나, 인스타 앱으로 바로 넘길 수 있다.
 * 캡션은 공유 시트가 대부분 버리므로 먼저 복사해 두고, 인스타에서 붙여넣게 안내한다.
 * 아이폰은 누른 직후에만 공유 창을 열 수 있어서(사용자 동작 유효 시간), 이미지는 화면이 뜰 때 미리 받아 둔다.
 */
export function ShareImages({ content }: { content: ContentView }) {
  const { content: repository, browser } = useRepositories();
  const supported = useSyncExternalStore(noSubscribe, browser.canShareFiles, () => false);
  const [files, setFiles] = useState<File[] | null>(null);
  const [failed, setFailed] = useState(false);
  const [notice, setNotice] = useState<string | null>(null);
  const urls = (content.cards ?? []).map((c) => c.imageUrl).filter((u): u is string => !!u);
  // 서명 주소는 만료 시각이 바뀌므로 경로만 비교한다
  const key = urls.map((u) => u.split("?")[0]).join("|");

  useEffect(() => {
    if (!supported || urls.length === 0) return;
    let live = true;
    repository.shareImages(urls)
      .then((f) => live && setFiles(f))
      .catch(() => live && setFailed(true));
    return () => {
      live = false;
    };
    // 카드 이미지가 바뀔 때만 다시 받는다
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [supported, key]);

  if (!supported || failed) return null;

  async function share() {
    if (!files) return;
    const caption = [content.caption, (content.hashtags ?? []).join(" ")].filter(Boolean).join("\n\n");
    try {
      const result = await browser.shareFiles(files, caption);
      if (result === "cancelled") return;
      setNotice(result === "copied" ? "캡션을 복사해 뒀어요. 인스타에서 붙여넣으세요." : null);
    } catch {
      setNotice("공유하지 못했어요. 아래 '결과물 내려받기'를 써주세요.");
    }
  }

  return (
    <div className="space-y-1.5">
      <Button className="w-full py-3" variant="secondary" busy={!files} onClick={share}>
        <span className="flex flex-col items-center">
          <span className="font-semibold">사진에 저장 · 인스타로 보내기</span>
          <span className="text-xs font-normal text-muted">
            카드 이미지 {urls.length}장을 공유 창으로 보내요. 캡션은 복사돼요
          </span>
        </span>
      </Button>
      {notice && <p className="text-center text-sm text-muted">{notice}</p>}
    </div>
  );
}
