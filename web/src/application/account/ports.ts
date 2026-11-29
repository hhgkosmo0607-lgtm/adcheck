import type { components } from "@/api/schema";

/** 화면이 쓰는 가입 동의·계정 삭제·제작 크레딧 동작. 서버 연결 방법은 구현에서 정한다. */
export interface AccountRepository {
  aiConnections(): Promise<components["schemas"]["AiConnection"][]>;
  connectAi(): Promise<components["schemas"]["AiConnectUrl"]>;
  disconnectAi(): Promise<void>;
  saveConsent(body: components["schemas"]["ConsentInput"]): Promise<components["schemas"]["ConsentStatus"]>;
  consents(): Promise<components["schemas"]["ConsentStatus"]>;
  deleteAccount(body: components["schemas"]["DeleteAccount"]): Promise<void>;
  /** 이번 달 남은 제작 크레딧 */
  credits(): Promise<components["schemas"]["CreditView"]>;
}
