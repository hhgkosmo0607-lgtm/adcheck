import { afterEach, describe, expect, it, vi } from "vitest";
import { pendingConsent } from "./pending-consent";
import { needsConsent, type ConsentInput } from "@/application/auth/consent";
import type { AccountRepository } from "@/application/account/ports";

const consent: ConsentInput = { terms: true, privacy: true, age14: true, marketing: false };
const key = "adcheck.pending-consent";

function storage() {
  const values = new Map<string, string>();
  const store = {
    getItem: vi.fn((name: string) => values.get(name) ?? null),
    setItem: vi.fn((name: string, value: string) => { values.set(name, value); }),
    removeItem: vi.fn((name: string) => { values.delete(name); }),
  };
  vi.stubGlobal("localStorage", store);
  return store;
}

function account(needed: boolean) {
  return {
    consents: vi.fn(async () => ({ needsConsent: needed })),
    saveConsent: vi.fn(async () => ({ needsConsent: false })),
    deleteAccount: vi.fn(),
    aiConnections: vi.fn(async () => []),
    connectAi: vi.fn(async () => ({ url: "https://example.invalid/auth" })),
    disconnectAi: vi.fn(async () => {}),
    credits: vi.fn(async () => ({ plan: "FREE" as const, remaining: 5 })),
  } satisfies AccountRepository;
}

afterEach(() => vi.unstubAllGlobals());

describe("기억한 가입 동의", () => {
  it("서버 확인 뒤 동의를 꺼내 한 번 저장한다", async () => {
    const store = storage();
    pendingConsent.remember(consent);
    const repository = account(true);
    repository.consents.mockImplementation(async () => {
      expect(store.getItem).not.toHaveBeenCalled();
      return { needsConsent: true };
    });
    expect(await needsConsent(repository, pendingConsent)).toBe(false);
    expect(repository.saveConsent).toHaveBeenCalledWith(consent);
    expect(pendingConsent.take()).toBeNull();
  });

  it("서버에 동의가 있으면 기억한 값을 건드리지 않는다", async () => {
    const store = storage();
    pendingConsent.remember(consent);
    const repository = account(false);
    expect(await needsConsent(repository, pendingConsent)).toBe(false);
    expect(store.getItem).not.toHaveBeenCalled();
    expect(repository.saveConsent).not.toHaveBeenCalled();
    expect(pendingConsent.take()).toEqual(consent);
  });

  it.each([null, "깨진 JSON", "null", "[]", '{"terms":"true"}'])("저장값 %s가 없거나 잘못되면 다시 동의를 받는다", async (raw) => {
    const store = storage();
    if (raw !== null) store.setItem(key, raw);
    const repository = account(true);
    expect(await needsConsent(repository, pendingConsent)).toBe(true);
    expect(repository.saveConsent).not.toHaveBeenCalled();
    expect(store.getItem(key)).toBeNull();
  });

  it("브라우저 저장이 차단되어도 다시 동의를 받을 수 있다", async () => {
    vi.stubGlobal("localStorage", {
      setItem() { throw Error("저장 차단"); },
      getItem() { throw Error("저장 차단"); },
    });
    expect(() => pendingConsent.remember(consent)).not.toThrow();
    expect(await needsConsent(account(true), pendingConsent)).toBe(true);
  });

  it("서버 저장 실패 시 동의 화면을 띄운다", async () => {
    storage();
    pendingConsent.remember(consent);
    const repository = account(true);
    repository.saveConsent.mockRejectedValueOnce(Error("저장 실패"));
    expect(await needsConsent(repository, pendingConsent)).toBe(true);
  });

  it("서버 확인 실패 시 기억한 동의를 꺼내지 않는다", async () => {
    storage();
    pendingConsent.remember(consent);
    const repository = account(true);
    repository.consents.mockRejectedValueOnce(Error("조회 실패"));
    await expect(needsConsent(repository, pendingConsent)).rejects.toThrow("조회 실패");
    expect(pendingConsent.take()).toEqual(consent);
  });
});
