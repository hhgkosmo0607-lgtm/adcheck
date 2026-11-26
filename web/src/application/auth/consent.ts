import type { AccountRepository } from "../account/ports";

export type ConsentInput = { terms: boolean; privacy: boolean; age14: boolean; marketing: boolean };
export const EMPTY_CONSENT: ConsentInput = { terms: false, privacy: false, age14: false, marketing: false };

export interface PendingConsentStore {
  remember(consent: ConsentInput): void;
  take(): ConsentInput | null;
}

export function checkRequired(c: ConsentInput) {
  if (!c.age14) throw new Error("만 14세 미만은 가입할 수 없습니다");
  if (!c.terms || !c.privacy) throw new Error("필수 동의 항목을 확인해주세요");
}

/** 서버 기록을 먼저 확인하고, 필요한 경우에만 기억한 동의를 꺼내 저장한다. */
export async function needsConsent(account: AccountRepository, pending: PendingConsentStore): Promise<boolean> {
  const status = await account.consents();
  if (!status.needsConsent) return false;
  const remembered = pending.take();
  if (!remembered) return true;
  try {
    await account.saveConsent(remembered);
    return false;
  } catch {
    return true;
  }
}
