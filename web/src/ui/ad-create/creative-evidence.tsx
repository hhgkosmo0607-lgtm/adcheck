"use client";

import { COMPARISON_CRITERION_MAX, COMPARISON_UNIT_MAX, REVIEW_QUOTE_MAX, type CreativeChoice, type EvidenceProduct } from "@/domain/ad-create/creative-choice";

/** 새 자료는 이번 광고에만 보관한다. 출처 링크를 열거나 수집하지 않는다. */
type EvidenceProps = { value: CreativeChoice; onChange: (v: CreativeChoice) => void; products: EvidenceProduct[] };

export function CreativeEvidenceFields({ value, onChange, products }: EvidenceProps) {
  if (!["COMPARISON", "REVIEW", "OFFER"].includes(value.direction)) return null;
  return <fieldset className="space-y-3 rounded-xl border border-line p-3 text-sm">
    <legend className="px-1 font-bold">이 광고에 사용할 자료</legend>
    <p className="text-xs text-muted">입력한 출처의 진실성과 사용 권한을 자동 검증하지 않아요. 게시 전에 직접 확인해주세요.</p>
    <ComparisonFields value={value} onChange={onChange} products={products} />
    <ReviewFields value={value} onChange={onChange} products={products} />
    <OfferFields value={value} onChange={onChange} products={products} />
  </fieldset>;
}

function ComparisonFields({ value, onChange, products }: EvidenceProps) {
  const c = value.evidence?.comparison ?? { criterion: "", unit: "", checkedOn: "", items: [], confirmed: false };
  if (value.direction !== "COMPARISON") return null;
  return <>

      <p>제품을 두 개 이상 고른 뒤, 같은 기준으로 비교할 수 있는 특징을 하나씩 골라주세요. 특징과 근거는 아래 제품별 자료에서 먼저 적을 수 있어요.</p>
      <label className="block">공통 비교 기준 ({COMPARISON_CRITERION_MAX}자 이하)
        <input
          className={fieldClass}
          maxLength={COMPARISON_CRITERION_MAX}
          value={c.criterion}
          placeholder="예: 휴대할 때 무게"
          onChange={e => onChange({
            ...value,
            evidence: {
              comparison: {
                ...c,
                confirmed: false,
                criterion: e.target.value
              }
            }
          })}
        />
      </label>
      <label className="block">공통 단위 또는 비교 방식 ({COMPARISON_UNIT_MAX}자 이하)
        <input
          className={fieldClass}
          maxLength={COMPARISON_UNIT_MAX}
          value={c.unit}
          placeholder="예: g, 뚜껑 포함 실측"
          onChange={e => onChange({
            ...value,
            evidence: {
              comparison: {
                ...c,
                confirmed: false,
                unit: e.target.value
              }
            }
          })}
        />
      </label>
      <label className="block">자료 기준일
        <input
          type="date"
          className={fieldClass}
          value={c.checkedOn}
          onChange={e => onChange({
            ...value,
            evidence: {
              comparison: {
                ...c,
                confirmed: false,
                checkedOn: e.target.value
              }
            }
          })}
        />
      </label>
      {products.map((p, n) => <label
        className="block"
        key={p.id}
      >{p.name}의 비교 특징
        <select
          className={fieldClass}
          value={c.items.find(i => i.productId === p.id)?.factId ?? ""}
          onChange={e => onChange({
            ...value,
            evidence: {
              comparison: {
                ...c,
                confirmed: false,
                items: [...c.items.filter(i => i.productId !== p.id && products.some(p => p.id === i.productId)), {
                  productId: p.id,
                  factId: e.target.value
                }]
              }
            }
          })}
        >
          <option value="">특징 선택</option>{p.facts.filter(f => f.evidence?.trim()).map(f => <option
            key={f.code}
            value={`p${n + 1}_${f.code}`}
          >{f.content}</option>)}
        </select>
      </label>)}
      <label className="flex gap-2">
        <input
          type="checkbox"
          checked={c.confirmed}
          onChange={e => onChange({
            ...value,
            evidence: {
              comparison: {
                ...c,
                confirmed: e.target.checked
              }
            }
          })}
        />고른 특징들이 같은 기준·단위·측정 조건으로 비교 가능한지 확인했어요.
      </label>
      </>;
}

function ReviewFields({ value, onChange, products }: EvidenceProps) {
  const r = value.evidence?.review ?? { productId: products[0]?.id ?? "", quote: "", sourceUrl: "", approved: false };
  if (value.direction !== "REVIEW") return null;
  return <>

      <p>제품 하나를 고르고, 실제 작성자가 남긴 원문({REVIEW_QUOTE_MAX}자 이하)과 출처를 넣어주세요. 없는 경험은 만들지 않아요.</p>
      <label className="block">실제 후기 원문
        <textarea
          className={fieldClass}
          maxLength={REVIEW_QUOTE_MAX}
          value={r.quote}
          onChange={e => onChange({
            ...value,
            evidence: {
              review: {
                ...r,
                productId: products[0]?.id ?? "",
                quote: e.target.value,
                approved: false
              }
            }
          })}
        />
      </label>
      <label className="block">후기 원문 출처
        <input
          type="url"
          className={fieldClass}
          maxLength={500}
          placeholder="https://..."
          value={r.sourceUrl}
          onChange={e => onChange({
            ...value,
            evidence: {
              review: {
                ...r,
                approved: false,
                sourceUrl: e.target.value
              }
            }
          })}
        />
      </label>
      <label className="flex gap-2">
        <input
          type="checkbox"
          checked={r.approved}
          onChange={e => onChange({
            ...value,
            evidence: {
              review: {
                ...r,
                approved: e.target.checked
              }
            }
          })}
        />이 후기의 실제 원문과 해당 제품을 확인했고, 광고에 인용할 수 있는지 확인했어요.
      </label>
      </>;
}

function OfferFields({ value, onChange, products }: EvidenceProps) {
  const o = value.evidence?.offer ?? {
    productId: products[0]?.id ?? "",
    startsOn: "",
    endsOn: "",
    conditions: "",
    sourceUrl: "",
    salesUrl: "",
    confirmed: false
  };
  if (value.direction !== "OFFER") return null;
  return <>

      <p>제품 하나의 원화 가격을 적어주세요. 가격·기간·조건·구매 링크를 캡션에 함께 표시해요.</p>
      {([['regularPrice', '정상가 (원)'], ['salePrice', '혜택가 (원)']] as const).map(([key, label]) => <label
        className="block"
        key={key}
      >{label}
        <input
          type="number"
          min={0}
          max={1000000000}
          step={1}
          className={fieldClass}
          value={o[key] ?? ""}
          onChange={e => onChange({
            ...value,
            evidence: {
              offer: {
                ...o,
                confirmed: false,
                productId: products[0]?.id ?? "",
                [key]: e.target.value === ""
                  ? undefined
                  : Number(e.target.value)
              }
            }
          })}
        />
      </label>)}
      {([['startsOn', '시작일 (한국 날짜, 포함)'], ['endsOn', '종료일 (한국 날짜, 포함)']] as const).map(([key, label]) => <label
        className="block"
        key={key}
      >{label}
        <input
          type="date"
          className={fieldClass}
          value={o[key]}
          onChange={e => onChange({
            ...value,
            evidence: {
              offer: {
                ...o,
                confirmed: false,
                [key]: e.target.value
              }
            }
          })}
        />
      </label>)}
      <label className="block">혜택 조건
        <textarea
          className={fieldClass}
          maxLength={300}
          placeholder="예: 회원 가입 후 쿠폰 적용, 1인 1개. 제한이 없으면 조건 없음"
          value={o.conditions}
          onChange={e => onChange({
            ...value,
            evidence: {
              offer: {
                ...o,
                confirmed: false,
                conditions: e.target.value
              }
            }
          })}
        />
      </label>
      {([['sourceUrl', '혜택 확인 출처'], ['salesUrl', '실제 구매 링크']] as const).map(([key, label]) => <label
        className="block"
        key={key}
      >{label}
        <input
          type="url"
          className={fieldClass}
          maxLength={500}
          placeholder="https://..."
          value={o[key]}
          onChange={e => onChange({
            ...value,
            evidence: {
              offer: {
                ...o,
                confirmed: false,
                [key]: e.target.value
              }
            }
          })}
        />
      </label>)}
      <label className="flex gap-2">
        <input
          type="checkbox"
          checked={o.confirmed}
          onChange={e => onChange({
            ...value,
            evidence: {
              offer: {
                ...o,
                confirmed: e.target.checked
              }
            }
          })}
        />정상가·혜택가·기간·조건·구매 링크가 실제 판매 조건과 일치하는지 확인했어요.
      </label>
      </>;
}

const fieldClass = "mt-1 w-full rounded-lg border border-line bg-background px-3 py-2";
