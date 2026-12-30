"use client";

import Link from "next/link";
import { useParams, useRouter, useSearchParams } from "next/navigation";
import { Suspense, useState } from "react";
import { useRepositories } from "@/application/repositories";
import { useDocuments } from "@/application/product/use-documents";
import { useLoad } from "@/application/shared/use-load";
import type { Genre, ProductDetail } from "@/application/shared/types";
import { makeHref } from "@/domain/make/make";
import { anyDocWorking } from "@/domain/product/documents";
import { groupFacts, readFacts } from "@/domain/product/facts";
import { specLinesOf } from "@/domain/product/specs";
import { Button, Card, Chip, ErrorText, Field, Input, LinkButton, PageTitle, Spinner } from "@/ui/shared";
import { DeleteButton } from "@/ui/shared/delete-button";
import { TabPanel, Tabs } from "@/ui/shared/tabs";
import { DocumentsPanel } from "./documents-panel";
import { FactList } from "./fact-list";
import { LinkFacts } from "./link-facts";
import { PhotoPicker } from "./photo-picker";
import { PriceInput } from "./price-input";
import { ProductPages } from "./product-pages";
import { SpecsEditor } from "./specs-editor";

const TABS = ["facts", "sources", "photos", "info", "made"] as const;
type Tab = (typeof TABS)[number];
const GROUP = "store";
const productDeleteMessage = (name: string) => `‘${name}’과 이 제품의 사실·문서·사진·만든 글을 함께 지워요. 되돌릴 수 없어요.`;

/** `/products/{id}` 제품 저장소: 사실 목록 / 자료 / 사진 / 기본 정보 / 만든 글. 고른 탭은 주소(`?tab=`)에 담는다. */
export default function ProductPage() {
  return (
    <Suspense fallback={<Spinner />}>
      <ProductStore />
    </Suspense>
  );
}

function ProductStore() {
  const repositories = useRepositories();
  const router = useRouter();
  const { id } = useParams<{ id: string }>();
  const asked = useSearchParams().get("tab");
  const tab: Tab = TABS.find(t => t === asked) ?? "facts";
  const { data, error, loading, reload } = useLoad(() => repositories.product.get({ id }), [id]);
  const refresh = () => void reload();
  // 자료 탭을 떠나 있어도 문서 읽기가 끝나면 사실 목록이 바뀌도록 여기서 지켜본다
  const docs = useDocuments(id, refresh);

  if (loading && !data) return <Spinner />;
  if (error && !data) return <ErrorText error={error} />;
  const d = data!;
  const facts = readFacts(d.facts);
  const groups = groupFacts(facts);
  const show = (next: string) => router.replace(`/products/${id}?tab=${next}`, { scroll: false });

  return (
    <>
      <Link href="/store" className="mb-2 inline-flex min-h-9 items-center text-sm font-semibold text-muted hover:text-ink">← 내 저장소</Link>
      <PageTitle title={d.product!.name!} sub={`확정 사실 ${groups.confirmed.length}개 · 사진 ${(d.photos ?? []).length}장`}
        action={<LinkButton href={makeHref(id)}>이 제품으로 만들기</LinkButton>} />
      <Tabs group={GROUP} label="제품 저장소" active={tab} onChange={show} tabs={[
        { id: "facts", label: "사실 목록", badge: groups.pending.length > 0 ? <Chip tone="warn">확정 대기 {groups.pending.length}</Chip> : undefined },
        { id: "sources", label: "자료", badge: anyDocWorking(docs.documents) ? <Chip tone="accent">읽는 중</Chip> : undefined },
        { id: "photos", label: "사진" },
        { id: "info", label: "기본 정보" },
        { id: "made", label: "만든 글" },
      ]} />
      <TabPanel group={GROUP} id={tab} className="pt-6">
        {error != null && <div className="mb-4"><ErrorText error={error} /></div>}
        {tab === "facts" && (
          <FactList key={id} productId={id} review={d.factReview} genre={d.product?.genre as Genre | undefined} facts={facts} onChange={refresh} />
        )}
        {tab === "sources" && (
          <div className="space-y-5">
            <Card>
              <h2 className="text-lg font-bold">문서</h2>
              <p className="mt-1 mb-4 text-sm text-muted">문서를 올리면 사실을 뽑아 ‘확정 대기’에 넣어요. 원문에 그대로 있는 내용만 뽑아요.</p>
              <DocumentsPanel docs={docs} />
            </Card>
            <Card>
              <h2 className="text-lg font-bold">판매 링크</h2>
              <p className="mt-1 mb-4 text-sm text-muted">판매 페이지를 읽어 사실 후보를 보여 줘요. 고른 것만 사실 목록에 들어가요.</p>
              <LinkFacts productId={id} salesUrl={d.product?.salesUrl} onAdded={refresh} onNeedLink={() => show("info")} />
            </Card>
          </div>
        )}
        {tab === "photos" && (
          <Card>
            <h2 className="mb-4 text-lg font-bold">사진</h2>
            <PhotoPicker productId={id} photos={d.photos ?? []} onChange={refresh} hasLink={!!d.product?.salesUrl} limit={d.photoLimit} />
          </Card>
        )}
        {tab === "info" && (
          <div className="max-w-3xl space-y-5">
            <Card>
              <h2 className="mb-4 text-lg font-bold">기본 정보</h2>
              <ProductInfoForm key={d.product!.id} detail={d} onSaved={refresh} />
            </Card>
            <Card>
              <h2 className="mb-1 text-lg font-bold">상세 정보 <span className="text-sm font-normal text-muted">(선택)</span></h2>
              <p className="mb-4 text-sm text-muted">용량·무게·크기·소재·구성품·관리법처럼 적어 주세요. 적은 그대로 상세페이지와 광고의 표에 들어가요.</p>
              <SpecsEditor key={d.product!.id} productId={id} salesUrl={d.product?.salesUrl} lines={specLinesOf(d.product?.specs?.lines)} onChange={refresh} />
            </Card>
            <Card>
              <h2 className="mb-1 text-lg font-bold">제품 삭제</h2>
              <p className="mb-4 text-sm text-muted">잘못 만든 제품을 저장소에서 지워요.</p>
              <DeleteButton label="제품 삭제" message={productDeleteMessage(d.product!.name!)}
                onDelete={() => repositories.product.remove({ id })}
                onDeleted={() => { router.replace("/store"); router.refresh(); }} />
            </Card>
          </div>
        )}
        {tab === "made" && <ProductPages productId={id} />}
      </TabPanel>
    </>
  );
}

function ProductInfoForm({ detail, onSaved }: { detail: ProductDetail; onSaved: () => void }) {
  const repositories = useRepositories();
  const p = detail.product!;
  const [name, setName] = useState(p.name ?? "");
  const [price, setPrice] = useState(p.price ?? "");
  const [salesUrl, setSalesUrl] = useState(p.salesUrl ?? "");
  const [target, setTarget] = useState(p.target ?? "");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<unknown>(null);
  const [saved, setSaved] = useState(false);

  async function submit(e: React.FormEvent) {
    e.preventDefault();
    setBusy(true);
    setError(null);
    setSaved(false);
    try {
      // 타깃은 비우면 브랜드 타깃을 쓰므로 빈 값도 보낸다
      await repositories.product.update({ id: p.id! }, { name: name.trim(), price: price.trim() || undefined, salesUrl: salesUrl.trim() || undefined, target: target.trim() });
      setSaved(true);
      onSaved();
    } catch (err) {
      setError(err);
    } finally {
      setBusy(false);
    }
  }

  return (
    <form onSubmit={submit} className="space-y-4">
      <Field label="제품 이름 *">
        <Input required maxLength={80} value={name} onChange={(e) => setName(e.target.value)} />
      </Field>
      <div className="grid gap-4 sm:grid-cols-2">
        <Field label="가격">
          <PriceInput placeholder="29,000원" value={price} onChange={setPrice} />
        </Field>
        <Field label="판매 링크" hint="자료 탭에서 이 주소의 사실과 사진을 가져올 수 있어요">
          <Input type="url" maxLength={500} placeholder="https://" value={salesUrl} onChange={(e) => setSalesUrl(e.target.value)} />
        </Field>
      </div>
      <Field label="이 제품의 타깃" hint="비워 두면 브랜드 설정의 타깃을 써요">
        <Input maxLength={200} placeholder="예: 가방 속 정리가 고민인 20대 직장인" value={target} onChange={(e) => setTarget(e.target.value)} />
      </Field>
      <ErrorText error={error} />
      <div className="flex items-center gap-3">
        <Button type="submit" variant="secondary" busy={busy}>
          저장
        </Button>
        {saved && <span role="status" className="text-sm text-ok">저장했어요</span>}
      </div>
    </form>
  );
}
