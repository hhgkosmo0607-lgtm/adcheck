"use client";

import { useEffect, useRef, useState } from "react";
import { anyDocWorking, documentProblem, newlyFinished } from "@/domain/product/documents";
import type { StoreDocument } from "@/domain/product/store-types";
import { useRepositories } from "../repositories";
import { useLoad } from "../shared/use-load";

/**
 * 제품의 자료(문서): 목록, 올리기, 지우기. 읽는 중인 문서가 있으면 조회가 끝난 2초 뒤 다시 읽는다.
 * 문서 읽기가 끝나거나 문서를 지우면 onFactsChanged로 사실 목록을 다시 읽게 한다.
 */
export function useDocuments(productId: string, onFactsChanged: () => void) {
  const { product } = useRepositories();
  const { data: documents, error, loading, reload } = useLoad(() => product.documents({ id: productId }), [productId]);
  const [uploading, setUploading] = useState<string[]>([]);
  const [problems, setProblems] = useState<unknown[]>([]);
  const seen = useRef<StoreDocument[] | null>(null);
  const notify = useRef(onFactsChanged);

  useEffect(() => {
    notify.current = onFactsChanged;
  });
  useEffect(() => {
    if (!documents) return;
    if (newlyFinished(seen.current, documents).length > 0) notify.current();
    seen.current = documents;
  }, [documents]);

  const working = anyDocWorking(documents);
  useEffect(() => {
    if (!working) return;
    let stopped = false;
    let timer: ReturnType<typeof setTimeout>;
    const poll = async () => {
      await reload();
      if (!stopped) timer = setTimeout(poll, 2000);
    };
    timer = setTimeout(poll, 2000);
    return () => {
      stopped = true;
      clearTimeout(timer);
    };
  }, [productId, working, reload]);

  /** 형식·크기가 맞는 파일만 올린다. 맞지 않거나 실패한 파일은 이유를 모아 보인다 */
  async function upload(files: File[]) {
    const found: unknown[] = [];
    const ok = files.filter(file => {
      const problem = documentProblem(file.name, file.size);
      if (problem) found.push(new Error(problem));
      return !problem;
    });
    setProblems(found);
    if (ok.length === 0) return;
    setUploading(ok.map(f => f.name));
    for (const file of ok) {
      try {
        await product.uploadDocument(productId, file);
      } catch (e) {
        found.push(e);
      }
      setUploading(prev => prev.filter(name => name !== file.name));
    }
    setUploading([]);
    setProblems([...found]);
    await reload();
  }

  async function remove(id: string) {
    await product.removeDocument({ id });
    await reload();
    onFactsChanged();
  }

  return { documents: documents ?? [], loading: loading && !documents, error, uploading, problems, upload, remove };
}
