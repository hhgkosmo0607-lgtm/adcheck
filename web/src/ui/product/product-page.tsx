"use client";

import { useRepositories } from "@/application/repositories";
import { useParams } from "next/navigation";
import { useState } from "react";
import { FactsPicker } from "@/ui/product/facts-picker";
import { PhotoPicker } from "@/ui/product/photo-picker";
import { SpecsEditor } from "@/ui/product/specs-editor";
import { ProductPages } from "@/ui/product/product-pages";
import { specLinesOf } from "@/domain/product/specs";
import { Button, Card, ErrorText, Field, Input, LinkButton, PageTitle, Spinner } from "@/ui/shared";
import { useLoad } from "@/application/shared/use-load";
import type { Genre, ProductDetail } from "@/application/shared/types";

/** 제품 관리: 이름·가격·링크, 사진, 장점. 새 광고 화면에서 하던 것을 따로 고칠 때. */
export default function ProductPage() {
  const repositories = useRepositories();
  const { id } = useParams<{ id: string }>();
  const { data, error, loading, reload } = useLoad(() => repositories.product.get({ id }), [id]);

  if (loading) return <Spinner />;
  if (error) return <ErrorText error={error} />;
  const d = data!;

  return (
    <>
      <PageTitle title={d.product!.name!} sub="제품 관리" action={<LinkButton href={`/new?product=${id}`}>이 제품으로 광고 만들기</LinkButton>} />
      <div className="space-y-5">
        <Card>
          <h2 className="mb-1 text-lg font-bold">블로그 글 · 상세페이지</h2>
          <p className="mb-4 text-sm text-muted">아래 사진·장점·상세 정보로 글을 만들어요. 자료에 없는 내용은 쓰지 않아요.</p>
          <ProductPages productId={id} />
        </Card>
        <Card>
          <h2 className="mb-4 text-lg font-bold">사진</h2>
          <PhotoPicker productId={id} photos={d.photos ?? []} onChange={() => void reload()} hasLink={!!d.product?.salesUrl} limit={d.photoLimit} />
        </Card>
        <Card>
          <h2 className="mb-1 text-lg font-bold">장점과 근거</h2>
          <p className="mb-4 text-sm text-muted">AI는 여기 적힌 장점만 광고에 써요.</p>
          <FactsPicker genre={d.product?.genre as Genre | undefined} productId={id} facts={d.facts ?? []} selectable={false} onChange={() => void reload()} />
        </Card>
        <Card>
          <h2 className="mb-1 text-lg font-bold">상세 정보 <span className="text-sm font-normal text-muted">(선택)</span></h2>
          <p className="mb-4 text-sm text-muted">용량·무게·크기·소재·구성품·관리법처럼 적어 주세요. 혼합형 광고에 적은 그대로 상세 카드의 표로 들어가요.</p>
          <SpecsEditor key={d.product!.id} productId={id} salesUrl={d.product?.salesUrl} lines={specLinesOf(d.product?.specs?.lines)} onChange={() => void reload()} />
        </Card>
        <Card>
          <h2 className="mb-4 text-lg font-bold">기본 정보</h2>
          <ProductInfoForm key={d.product!.id} detail={d} onSaved={() => void reload()} />
        </Card>
      </div>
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
          <Input maxLength={40} placeholder="29,000원" value={price} onChange={(e) => setPrice(e.target.value)} />
        </Field>
        <Field label="판매 링크" hint="캡션에 '프로필 링크' 안내가 들어가요">
          <Input type="url" maxLength={500} placeholder="https://" value={salesUrl} onChange={(e) => setSalesUrl(e.target.value)} />
        </Field>
      </div>
      <Field label="이 제품의 타깃" hint="비워두면 브랜드 타깃을 써요. 광고 만들 때 바꾸면 여기에 저장돼요">
        <Input maxLength={200} placeholder="예: 가방 속 정리가 고민인 20대 직장인" value={target} onChange={(e) => setTarget(e.target.value)} />
      </Field>
      <ErrorText error={error} />
      <div className="flex items-center gap-3">
        <Button type="submit" busy={busy}>
          저장
        </Button>
        {saved && <span className="text-sm text-ok">저장했어요</span>}
      </div>
    </form>
  );
}
