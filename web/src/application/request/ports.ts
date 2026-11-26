import type { components } from "@/api/schema";

/** 화면이 쓰는 광고 요청·답변·버전 동작. 서버 연결 방법은 구현에서 정한다. */
export interface RequestRepository {
  remove(params: { id: string }): Promise<void>;
  create(body: components["schemas"]["CreateRequest"]): Promise<components["schemas"]["RequestView"]>;
  answer(params: { id: string; }, body: components["schemas"]["AnswerRequest"]): Promise<components["schemas"]["RequestView"]>;
  version(params: { id: string; version: number; }): Promise<components["schemas"]["ContentView"]>;
  regenerate(params: { id: string; }): Promise<components["schemas"]["RequestView"]>;
  versions(params: { id: string; }): Promise<components["schemas"]["VersionSummary"][]>;
  list(): Promise<components["schemas"]["RequestSummary"][]>;
  get(params: { id: string; }): Promise<components["schemas"]["RequestView"]>;
}
