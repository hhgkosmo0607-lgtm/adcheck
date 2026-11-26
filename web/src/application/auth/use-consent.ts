"use client";

import { useCallback } from "react";
import { useRepositories } from "../repositories";
import { needsConsent } from "./consent";

export function useConsent() {
  const { account, pendingConsent } = useRepositories();
  const check = useCallback(() => needsConsent(account, pendingConsent), [account, pendingConsent]);
  return { needsConsent: check, rememberConsent: pendingConsent.remember };
}
