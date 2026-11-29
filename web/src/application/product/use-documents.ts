"use client";

import { useEffect, useRef, useState } from "react";
import { anyDocWorking, documentProblem, newlyFinished } from "@/domain/product/documents";
import type { StoreDocument } from "@/domain/product/store-types";
import { useRepositories } from "../repositories";
import { useLoad } from "../shared/use-load";
import { usePoll } from "../shared/use-poll";

/**
 * 제품의 자료(문서): 목록, 올리기, 지우기. 읽는 중인 문서가 있으면 조회가 끝난 2초 뒤 다시 읽는다.
 * 문서 읽기가 끝나거나 문서를 지우면 onFactsChanged로 사실 목록을 다시 읽게 한다.
 * 제품 화면 전체에서 한 번 부른다: 자료 탭을 떠나 있어도 읽기가 끝나면 사실 목록이 바뀌어야 한다.
 */
export function useDocuments(productId: string, onFactsChanged: () => void) {
  const { product } = useRepositories();
  return useDocumentList(productId, () => product.documents({ id: productId }), file => product.uploadDocument(productId, file),
    id => product.removeDocument({ id }), onFactsChanged);
}

/**
 * 자료 한꺼번에 넣기: 브랜드에 올린 문서. 서버가 읽으며 사실을 제품별로 나누고, 없는 제품은 새로 만든다.
 * 읽기가 끝나거나 문서를 지우면 onProductsChanged로 제품 목록(사실 수)을 다시 읽게 한다.
 */
export function useBrandDocuments(brandId: string, onProductsChanged: () => void) {
  const { product } = useRepositories();
  return useDocumentList(brandId, () => product.brandDocuments({ brandId }), file => product.uploadBrandDocument(brandId, file),
    id => product.removeDocument({ id }), onProductsChanged);
}

function useDocumentList(key: string, list: () => Promise<StoreDocument[]>, send: (file: File) => Promise<unknown>,
  drop: (id: string) => Promise<void>, onChanged: () => void) {
  const { data: documents, error, loading, reload } = useLoad(list, [key]);
  const [uploading, setUploading] = useState<string[]>([]);
  const [problems, setProblems] = useState<unknown[]>([]);
  const seen = useRef<StoreDocument[] | null>(null);
  const notify = useRef(onChanged);

  useEffect(() => {
    notify.current = onChanged;
  });
  useEffect(() => {
    if (!documents) return;
    if (newlyFinished(seen.current, documents).length > 0) notify.current();
    seen.current = documents;
  }, [documents]);

  usePoll(anyDocWorking(documents) ? key : "", reload);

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
        await send(file);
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
    await drop(id);
    await reload();
    onChanged();
  }

  return { documents: documents ?? [], loading: loading && !documents, error, uploading, problems, upload, remove };
}

export type Documents = ReturnType<typeof useDocuments>;
