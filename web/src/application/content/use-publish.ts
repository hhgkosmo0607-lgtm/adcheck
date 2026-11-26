"use client";

import { useEffect, useState } from "react";
import { useRepositories } from "../repositories";
import { useLoad } from "../shared/use-load";
import type { ContentView, IgAccountView } from "../shared/types";

export function usePublish(brandId: string, content: ContentView) {
  const repositories = useRepositories();
  const account = useLoad(() => repositories.brand.instagram(brandId), [brandId]);
  const posts = useLoad(
    () => repositories.content.posts({ contentId: content.id! }),
    [content.id],
  );
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<unknown>(null);

  const queued = posts.data?.find((p) => p.status === "QUEUED");
  const pending = !!queued;
  // 하루 게시 한도 등으로 미뤄진 게시: 그 시각에 서버가 자동으로 다시 시도한다
  const deferred = queued?.scheduledAt ? queued : null;
  const waiting = !!deferred;
  const { reload: reloadPosts } = posts;
  useEffect(() => {
    if (!pending) return;
    const t = setInterval(() => void reloadPosts(), waiting ? 60_000 : 3000);
    return () => clearInterval(t);
  }, [pending, waiting, reloadPosts]);

  async function publish(acc: IgAccountView) {
    setBusy(true);
    setError(null);
    try {
      await repositories.content.publish({ contentId: content.id! }, { igAccountId: acc.id! });
      await posts.reload();
    } catch (err) {
      setError(err);
    } finally {
      setBusy(false);
    }
  }
  const published = posts.data?.find(p => p.status === "PUBLISHED");
  return { account, posts, busy, error, pending, deferred, published, publish };
}
