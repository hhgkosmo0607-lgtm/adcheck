"use client";

import { Card, Spinner } from "@/ui/shared";
import { stageText } from "@/domain/page/page";
import type { PageView } from "@/domain/page/types";

export function PageProgress({ page }: { page: PageView }) {
  return (
    <Card>
      <div className="flex items-center gap-3">
        <Spinner />
        <div>
          <p className="font-bold">{stageText(page)}</p>
          <p className="text-sm text-muted">보통 몇 분 걸려요. 이 화면을 닫아도 계속 만들어요.</p>
        </div>
      </div>
    </Card>
  );
}
