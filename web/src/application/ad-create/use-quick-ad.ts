"use client";

import { withConfirmedFacts } from "@/domain/product/facts";
import { useCallback, useState } from "react";
import { useRepositories } from "../repositories";
import { useLoad } from "../shared/use-load";
import type { Brand, Genre, Goal, Template, ProductDetail, PhotoView } from "../shared/types";
import type { LookValue, AdOptions } from "@/domain/ad-create/types";
import { adReady, maximumProducts, selectedTemplate } from "@/domain/ad-create/preparation";
import { defaultGenre } from "@/domain/ad-create/default-genre";
import { defaultLook, validColor } from "@/domain/ad-create/look";
import { minimumCards, compositionProblem, isPhotoOnly, isMixed } from "@/domain/ad-create/composition";
import { buildAdRequest, chosenFactCodes } from "@/domain/ad-create/request";
import { extrasError, mixedFlow, type AdExtras } from "@/domain/ad-create/mixed-flow";
import { defaultOptions, effectiveOptions as resolveOptions } from "@/domain/ad-create/options";

/** @param initialFactCodes 만들기에서 고른 사실 번호. 그 제품 하나로 만들 때만 보낸다 (비었으면 확정 사실을 모두 쓴다) */
export function useQuickAd({ brandId, brand, initialProductId, initialFactCodes = [], onCreated }: { brandId: string; brand: Brand; initialProductId: string | null; initialFactCodes?: string[]; onCreated: (id: string) => void }) {
  const repositories = useRepositories();
  const products = useLoad(() => repositories.product.list({ brandId }), [brandId]);
  const account = useLoad(() => repositories.brand.instagram(brandId), [brandId]);
  const [chosen, setChosen] = useState<string | null>(initialProductId);
  // 기본은 새 제품 (제품 화면의 '이 제품으로 광고 만들기'로 왔을 때만 그 제품)

  const [mode, setMode] = useState<"PRODUCTS" | "TOPIC">("PRODUCTS");
  const [selectedIds, setSelectedIds] = useState<string[]>(initialProductId ? [initialProductId] : []);
  const productId = chosen && selectedIds.includes(chosen) ? chosen : selectedIds[0] ?? null;
  const [topic, setTopic] = useState("");
  const [content, setContent] = useState("");
  const [topicPhotos, setTopicPhotos] = useState<PhotoView[]>([]);
  const [keys, setKeys] = useState<Record<string, string>>({});
  const [details, setDetails] = useState<Record<string, ProductDetail>>({});
  const rememberKey = useCallback((id: string, code: string) => setKeys(prev => ({ ...prev, [id]: code })), []);
  const rememberDetail = useCallback((id: string, detail: ProductDetail) => setDetails(prev => ({ ...prev, [id]: detail })), []);
  const [goals, setGoals] = useState<Record<"PRODUCTS" | "TOPIC", Goal>>({ PRODUCTS: "PURCHASE", TOPIC: "INTEREST" });
  const goal = goals[mode];
  const setGoal = (value: Goal) => setGoals(prev => ({ ...prev, [mode]: value }));
  const [text, setText] = useState("");
  const [chosenTemplate, setTemplate] = useState<Template | null>(null);
  const [targetOverride, setTargetOverride] = useState("");
  const [look, setLook] = useState<LookValue>(() => defaultLook(brand));
  const [options, setOptions] = useState<AdOptions>(() => defaultOptions(brand));
  const [chosenGenre, setGenre] = useState<Genre | null>(null);
  const [extras, setExtras] = useState<AdExtras>({});
  const [chosenCount, setCount] = useState<number | null>(null);
  const [making, setMaking] = useState(false);
  const [uploading, setUploading] = useState(false);
  const [error, setError] = useState<unknown>(null);
  const genre: Genre | null = defaultGenre(chosenGenre, details[productId ?? ""]?.product?.genre ?? products.data?.find(p => p.id === productId)?.genre, products.data ?? []);
  const template = selectedTemplate(chosenTemplate, genre, mode, selectedIds.length);
  const photoOnly = isPhotoOnly(template);
  const mixed = isMixed(template);
  // 제품을 바꾸면 이전 제품의 자료를 숨기고 요청에서도 뺀다.
  const activeExtras: AdExtras = { review: extras.review?.productId === productId ? extras.review : undefined, offer: extras.offer?.productId === productId ? extras.offer : undefined };
  const minCards = minimumCards(template, mode, selectedIds.length);
  const effectiveOptions = resolveOptions(options, template, genre);
  const photos = selectedIds.flatMap(id => details[id]?.photos ?? []).concat(mode === "TOPIC" ? topicPhotos : []);
  const evidenceProducts = selectedIds.map(id => ({ id, name: details[id]?.product?.name ?? products.data?.find(p => p.id === id)?.name ?? "제품", facts: (details[id]?.facts ?? []).map(f => ({ code: f.code ?? "", content: f.content ?? "", evidence: f.evidence })) }));
  const creativeProblem = mixed ? extrasError(activeExtras, evidenceProducts) : null;
  const templateProblem = compositionProblem(template, photos.length);
  const totalFacts = selectedIds.reduce((n, id) => n + (details[id]?.facts?.length ?? 0), 0);
  const flow = mixedFlow(selectedIds.reduce((n, id) => n + (details[id]?.facts?.filter(f => f.evidence?.trim()).length ?? 0), 0), photos.some(p => p.kind === "SCENE"),
    selectedIds.some(id => (details[id]?.product?.specs?.lines?.length ?? 0) > 0), activeExtras, photos.length, chosenCount);
  const count = mixed && chosenCount !== null ? flow.count : chosenCount;
  if (mixed && chosenCount !== null && chosenCount !== count) setCount(count);
  const salesUrl = details[productId ?? ""]?.product?.salesUrl;
  const ready = adReady(mode, topic, content, selectedIds, details, keys);
  const maxProducts = maximumProducts(mode);
  function selectProduct(id: string) {
    setSelectedIds(prev => prev.includes(id) ? prev.filter(x => x !== id) : prev.length < maxProducts ? [...prev, id] : prev);
    setChosen(id); setError(null);
  }
  function move(id: string, step: number) {
    setSelectedIds(prev => {
      const next = [...prev]; const i = next.indexOf(id); const j = i + step;
      if (j >= 0 && j < next.length) [next[i], next[j]] = [next[j], next[i]];
      return next;
    });
  }
  async function uploadTopic(files: FileList | null) {
    if (!files) return; setUploading(true); setError(null);
    try {
      for (const file of Array.from(files).slice(0, 15 - topicPhotos.length)) {
        const photo = await repositories.brand.uploadTopicPhoto(brandId, file);
        setTopicPhotos(prev => [...prev, photo]);
      }
    } catch (e) { setError(e); } finally { setUploading(false); }
  }
  async function make() {
    if (!ready || !genre) return;
    if (creativeProblem) return setError(new Error(creativeProblem));
    if (templateProblem) return setError(new Error(templateProblem));
    if (!validColor(look.color)) return setError(new Error("카드 색은 #1F2A44 같은 6자리 색 코드로 적어주세요"));
    if (selectedIds.length > maxProducts) return setError(new Error(`주제 정보글에 연결할 관련 제품은 ${maxProducts}개까지 골라주세요`));
    setMaking(true); setError(null);
    try {
      // 저장된 특징을 다시 읽어 삭제·수정한 정보로 요청한다.
      for (const id of selectedIds) {
        const d = withConfirmedFacts(await repositories.product.get({ id }));
        if (!d.facts?.some(f => f.evidence?.trim())) throw new Error(`${d.product?.name}에 근거가 있는 확정 사실이 없어요. 사실 목록에서 확정하거나 근거를 적어 주세요`);
      }
      const r = await repositories.request.create(buildAdRequest({
        brandId, mode, topic, content, productIds: selectedIds, photoIds: topicPhotos.map(p => p.id!),
        keyFact: keys[selectedIds[0]], goal, template, genre, text, count: photoOnly ? null : count, target: targetOverride,
        look, options: effectiveOptions, extras: mixed ? activeExtras : undefined,
        factCodes: chosenFactCodes(mode, selectedIds, initialProductId, initialFactCodes),
      }));
      onCreated(r.id!);
    } catch (e) { setError(e); setMaking(false); }
  }

  return { mixed, flow, extras: activeExtras, setExtras, salesUrl, photoOnly, templateProblem, evidenceProducts, creativeProblem, products, account, chosen, setChosen, mode, setMode, selectedIds, setSelectedIds, productId, topic, setTopic, content, setContent, topicPhotos, setTopicPhotos, rememberKey, rememberDetail, goal, setGoal, text, setText, setTemplate, targetOverride, setTargetOverride, look, setLook, options, setOptions, setGenre, count, setCount, making, uploading, error, genre, template, minCards, effectiveOptions, photos, totalFacts, ready, selectProduct, move, uploadTopic, make };
}
