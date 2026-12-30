"use client";

import { useState } from "react";
import { displayPrice } from "@/domain/product/price";
import { Input } from "@/ui/shared";

/** 입력할 때는 원래 값을 편집하고, 칸을 벗어나면 원화로 보여 준다. */
export function PriceInput({ value, onChange, placeholder }: {
  value: string; onChange: (price: string) => void; placeholder: string;
}) {
  const [editing, setEditing] = useState(false);
  return <Input maxLength={40} placeholder={placeholder} value={editing ? value : displayPrice(value)}
    onFocus={() => setEditing(true)} onBlur={() => setEditing(false)} onChange={e => onChange(e.target.value)} />;
}
