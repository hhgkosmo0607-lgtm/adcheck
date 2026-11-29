"use client";

import { chosenFactCodes } from "@/domain/ad-create/request";
import { photoOnlyCards } from "@/domain/ad-create/composition";

import type { ReactNode } from "react";
import { useRepositories } from "@/application/repositories";
import { useLoad } from "@/application/shared/use-load";
import { createSummary } from "@/domain/ad-create/summary";
import { CreateSummary } from "./create-summary";
import { targetSuggestions } from "@/domain/ad-create/target-suggestions";
import { useQuickAd } from "@/application/ad-create/use-quick-ad";
import { useRouter } from "next/navigation";
import { ProductMaterials } from "./product-materials";
import { ProductPicker } from "@/ui/product/product-picker";
import { cx, ErrorText, Spinner, Textarea } from "@/ui/shared";
import type { Brand, Goal } from "@/application/shared/types";
import { GOAL } from "@/domain/shared/labels";
import { MixedExtras } from "./mixed-extras";
import { CompositionPicker } from "./composition-picker";
import { CountPicker } from "./count-picker";
import { GenrePicker } from "./genre-picker";
import { LookPicker } from "./look-picker";
import { lookSummary } from "@/domain/ad-create/look";
import { TopicPhotos } from "./topic-photos";
import { MixedCardsSummary } from "./mixed-cards-summary";
import { OptionsPicker } from "./options-picker";
import { optionsSummary } from "@/domain/ad-create/options";

/** 광고 제작 한 화면: AI 특징 찾기·직접 입력과 구성·배치 선택을 함께 제공한다. */
export function QuickAd({ brandId, brand, initialProductId, initialFactCodes = [], brandPicker }: { brandId: string; brand: Brand; initialProductId: string | null; initialFactCodes?: string[]; brandPicker?: ReactNode }) {
  const router = useRouter();
  const repositories = useRepositories();
  const genres = useLoad(() => repositories.genre.list(), []);
  const { mixed, flow, extras, setExtras, salesUrl, photoOnly, templateProblem, evidenceProducts, creativeProblem, products, account, setChosen, mode, setMode, selectedIds, setSelectedIds, productId, topic, setTopic, content, setContent, topicPhotos, setTopicPhotos, rememberKey, rememberDetail, goal, setGoal, text, setText, setTemplate, targetOverride, setTargetOverride, look, setLook, options, setOptions, setGenre, count, setCount, making, uploading, error, genre, template, minCards, effectiveOptions, photos, totalFacts, ready, selectProduct, move, uploadTopic, make } = useQuickAd({ brandId, brand, initialProductId, initialFactCodes, onCreated: id => router.push(`/requests/${id}`) });

  function goToMaterial(role: string) {
    if (role === "PHOTO") role = "SCENE";
    const target = document.getElementById(`mixed-${productId}-${role}`);
    if (!target) return;
    for (let parent = target.parentElement; parent; parent = parent.parentElement) {
      if (parent instanceof HTMLDetailsElement) parent.open = true;
    }
    target.scrollIntoView({ behavior: "smooth", block: "start" });
    target.focus({ preventScroll: true });
  }

  if (products.loading) return <Spinner />;
  if (products.error) return <ErrorText error={products.error} />;
  const auto = account.data?.autoPublish && account.data.canPublish;
  const summary = createSummary({
    brandName: brand.name ?? "브랜드", productNames: selectedIds.map(id => products.data?.find(p => p.id === id)?.name ?? "제품"),
    mode, topic, content, genre, template, count, mixedCount: flow.count, photoCount: photos.length,
    look, ready, creativeProblem, templateProblem, target: targetOverride, uploading,
  });

  return (
    <div className="lg:grid lg:grid-cols-[minmax(0,1fr)_320px] lg:items-start lg:gap-8">
      <div className="min-w-0">
        {brandPicker}
        {chosenFactCodes(mode, selectedIds, initialProductId, initialFactCodes) && (
          <p className="mb-5 rounded-lg bg-wash px-3 py-2 text-sm text-muted" role="note">만들기에서 고른 사실 {initialFactCodes.length}개만 이 광고에 써요.</p>
        )}
        <div className="space-y-8 pb-28 lg:pb-0">
          <Section n={1} title="무엇을 만들까요?" sub="제품을 고르거나, 다루고 싶은 주제를 적어주세요.">
            <div className="mb-4 flex gap-2" role="group" aria-label="제작 대상">
              {(["PRODUCTS", "TOPIC"] as const).map(m => <button key={m} type="button" aria-pressed={mode === m}
                className={cx("rounded-xl border px-4 py-3 font-semibold", mode === m ? "border-accent bg-tint font-semibold text-accent-strong" : "border-line")}
                onClick={() => setMode(m)}>{m === "PRODUCTS" ? "제품 소개" : "주제 정보글"}</button>)}
            </div>
            <div hidden={mode !== "TOPIC"} className="mb-5 space-y-3">
              <Textarea aria-label="다루고 싶은 주제" maxLength={200} value={topic} onChange={e => setTopic(e.target.value)} placeholder="예: 작은 방에 두기 좋은 조명 고르는 법" />
              <Textarea aria-label="꼭 넣을 내용과 참고 자료" maxLength={3000} className="min-h-32" value={content} onChange={e => setContent(e.target.value)} placeholder="꼭 넣을 내용과 참고 자료를 적어주세요. 예: 책상용 조명은 각도 조절 여부를 확인하기. 참고한 글의 내용과 출처도 함께 적어도 좋아요." />
              <p className="text-sm text-muted">관련 제품은 아래에서 연결해도 되고, 제품 없이 만들어도 돼요.</p>
            </div>
            <ProductPicker
              brandId={brandId}
              products={products.data ?? []}
              selectedId={productId}
              selectedIds={selectedIds}
              startAdding={!initialProductId}
              onSelect={selectProduct}
              onCreated={(id) => {
                selectProduct(id);
                void products.reload();
              }}
              onDeleted={(id) => {
                setSelectedIds(prev => prev.filter(x => x !== id));
                if (id === productId) setChosen(null);
                void products.reload();
              }}
            />
          </Section>

          {(selectedIds.length > 0 || mode === "TOPIC") && (
            <>
              <Section n={2} title={mode === "TOPIC" ? "어떤 분야인가요?" : "어떤 광고인가요?"} sub="장르에 따라 카드 구성과 문구 방식이 달라져요.">
                <GenrePicker value={genre} onChange={setGenre} showExamples={false} hint={mode === "TOPIC" ? "표지 → 주제 내용 → 관련 제품(선택) → 핵심 정리로 만들어요." : selectedIds.length > 1 ? "표지 뒤에 고른 순서대로 각 제품을 소개해요." : undefined} />
                {mode !== "TOPIC" && <div className="mt-4">
                  <CompositionPicker template={template} onTemplateChange={setTemplate} layout={effectiveOptions.textLayout}
                    onLayoutChange={(textLayout) => setOptions({ ...options, textLayout })} genre={genre}
                    photoOnlyAvailable={mode === "PRODUCTS" && selectedIds.length <= 1} photoCount={photos.length} />
                </div>}
              </Section>

              <Section n={3} title={mode === "TOPIC" ? "자료와 관련 제품" : "제품별 사진 · 특징"} sub="소개 순서대로 제품을 고르고, 각 제품의 사진과 특징을 따로 확인해주세요.">
                {mode === "TOPIC" && <TopicPhotos uploading={uploading} topicPhotos={topicPhotos} setTopicPhotos={setTopicPhotos} uploadTopic={uploadTopic} />}
                <div className="mb-4 flex flex-wrap gap-2" role="tablist" aria-label="제품별 자료">
                  {selectedIds.map((id, i) => <div key={id} className="rounded-xl border border-line p-2">
                    <button type="button" role="tab" aria-selected={productId === id} className={cx("rounded-lg px-3 py-2 text-sm", productId === id && "bg-tint font-semibold text-accent-strong")}
                      onClick={() => setChosen(id)}>{i + 1}. {products.data?.find(p => p.id === id)?.name ?? "제품"}</button>
                    <button type="button" aria-label={`${i + 1}번 제품 앞으로`} disabled={i === 0} className="px-2 disabled:opacity-30" onClick={() => move(id, -1)}>←</button>
                    <button type="button" aria-label={`${i + 1}번 제품 뒤로`} disabled={i === selectedIds.length - 1} className="px-2 disabled:opacity-30" onClick={() => move(id, 1)}>→</button>
                  </div>)}
                </div>
                {selectedIds.map(id => <div key={id} hidden={productId !== id && selectedIds.includes(productId ?? "")} role="tabpanel">
                  <ProductMaterials id={id} genre={genre} template={template} layout={effectiveOptions.textLayout} onChange={rememberDetail} onKey={rememberKey} />
                </div>)}
              </Section>

              {mixed && <MixedExtras key={productId} value={extras} onChange={setExtras} products={evidenceProducts} salesUrl={salesUrl} />}

              {/* 타깃은 선택 입력. 비워 두면 이 제품을 살 만한 누구나를 대상으로 쓴다. */}
              <Section n={4} title="누구에게 보여줄까요?" sub="비워 두면 이 제품을 살 만한 누구나에게 맞춰 써요">
                <div className="mb-3 flex flex-wrap gap-2" role="group" aria-label="타깃 빠른 선택">
                  {targetSuggestions(genre).map(target => (
                    <button key={target} type="button" onClick={() => setTargetOverride(target)} aria-pressed={targetOverride.trim() === target}
                      className={`max-w-full rounded-xl border px-3 py-2 text-left text-sm hover:border-accent ${targetOverride.trim() === target ? "border-accent font-semibold" : "border-line"}`}>
                      {target}
                    </button>
                  ))}
                </div>
                <Textarea aria-label="광고를 보여줄 사람" maxLength={200} className="min-h-24" value={targetOverride} placeholder="예: 아침마다 출근 준비로 바쁜 30대 직장인. 실용적인 제품을 찾지만 고르는 데 시간을 많이 쓰고 싶지 않은 사람" onChange={(e) => setTargetOverride(e.target.value)} />
              </Section>

              {/* 말투·색은 광고마다 고른다. 안 건드려도 지난번(처음이면 기본값)으로 알아서 만든다 */}
              <details open className="group rounded-2xl border border-line bg-surface p-4">
                <summary className="flex cursor-pointer list-none items-center gap-2">
                  <span className="font-bold">말투 · 카드 색</span>
                  <span className="text-sm text-muted">{lookSummary(look)}</span>
                  <span className="ml-auto text-sm text-accent group-open:hidden">바꾸기</span>
                </summary>
                <div className="mt-4">
                  <LookPicker value={look} onChange={setLook} photoUrls={photos.map((x) => x.url!).filter(Boolean)} lastColor={brand.design?.primaryColor} />
                </div>
              </details>

              {/* 사진 쓰는 방식·글 배치·가격·배경 지우기. 안 건드리면 지난번(처음이면 AI가 알아서) */}
              <details open className="group mt-3 rounded-2xl border border-line bg-surface p-4">
                <summary className="flex cursor-pointer list-none items-center gap-2">
                  <span className="font-bold">광고 옵션</span>
                  <span className="text-sm text-muted">{mixed ? "카드 역할에 맞춰 자동" : optionsSummary(effectiveOptions)}</span>
                  <span className="ml-auto text-sm text-accent group-open:hidden">바꾸기</span>
                </summary>
                <div className="mt-4">
                  {mixed && <p className="mb-3 text-sm text-muted">가격은 위의 더 넣을 카드에서 혜택 자료로 적어주세요. 사진과 글 배치는 카드 역할에 맞춰 정해져요.</p>}
                  {photoOnly ? <p className="mb-3 text-sm text-muted">사진만 구성은 올린 사진을 순서대로 모두 쓰고, 가격·글 배치는 넣지 않아요.</p> : null}
                  <OptionsPicker value={effectiveOptions} onChange={setOptions} genre={genre} showTextLayout={mode === "TOPIC"} showPrice={mode === "PRODUCTS" && selectedIds.length === 1 && !photoOnly && !mixed} showPhotoUse={!photoOnly && !mixed} />
                </div>
              </details>
              <details open className="rounded-2xl border border-line bg-surface p-4">
                <summary className="cursor-pointer font-bold">목적 · 추가 요청 <span className="ml-2 text-sm font-normal text-muted">{GOAL[goal]}</span></summary>
                <div className="mt-4 space-y-4">
                  <div className="flex flex-wrap gap-2" role="group" aria-label="광고 목적">
                    {(["PURCHASE", "AWARENESS", "INTEREST", "EVENT"] as Goal[]).map((g) => (
                      <button key={g} type="button" aria-pressed={goal === g} onClick={() => setGoal(g)}
                        className={cx("rounded-full border px-3 py-2 text-sm", goal === g ? "border-accent bg-tint font-semibold text-accent-strong" : "border-line bg-wash")}>
                        {GOAL[g]}
                      </button>
                    ))}
                  </div>
                  <Textarea aria-label="추가 요청" maxLength={1000} value={text} onChange={(e) => setText(e.target.value)} placeholder="분위기, 피하고 싶은 표현 등 (선택)" />
                </div>
              </details>

              {mixed ? <Section n={5} title="몇 장으로 만들까요?">
                <CountPicker value={count} min={flow.min} max={flow.max} autoCount={flow.max} onChange={setCount} photoCount={photos.length} factCount={totalFacts} />
                <MixedCardsSummary flow={flow} onNavigate={goToMaterial} />
              </Section> : photoOnly ? <Section n={5} title="몇 장으로 만들까요?" sub="사진만 구성은 올린 사진 수만큼 카드가 만들어져요 (2~10장).">
                <p className="text-sm text-muted">{photoOnlyCards(photos.length) !== null ? `지금 사진 ${photos.length}장 → 카드 ${photoOnlyCards(photos.length)}장${photos.length > 10 ? " (앞 10장만 써요)" : ""}` : `사진이 ${photos.length}장이에요. 2장 이상 올려 주세요.`}</p>
              </Section> : <Section n={5} title="몇 장으로 만들까요?" sub={`기본은 추천이에요: 내용과 제품 수에 맞춰 장수를 정해요. 직접 ${minCards}~10장으로 정할 수도 있어요.`}>
                <CountPicker
                  value={count === null ? null : Math.max(count, minCards)}
                  min={minCards}
                  max={10}
                  onChange={setCount}
                  photoCount={photos.length}
                  factCount={totalFacts}
                  factLabel="특징"
                  topic={mode === "TOPIC"}
                />
              </Section>}
            </>
          )}
        </div>
      </div>
      <CreateSummary layout={effectiveOptions.textLayout} summary={summary} error={error} making={making} onMake={make}
        genreLabel={genres.data?.find(g => g.id === summary.genre)?.label ?? "선택 전"}
        autoPublishUsername={auto ? account.data?.username : null} />
    </div>
  );
}

function Section({ n, title, sub, children }: { n: number; title: string; sub?: string; children: React.ReactNode }) {
  return (
    <section>
      <h2 className="text-xl font-bold tracking-tight">
        <span className="mr-2 text-muted">{n}</span>
        {title}
      </h2>
      {sub && <p className="mt-1 mb-4 text-[15px] text-muted">{sub}</p>}
      {children}
    </section>
  );
}
