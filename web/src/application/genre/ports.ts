import type { components } from "@/api/schema";

/** 화면이 쓰는 장르 목록 동작. 서버 연결 방법은 구현에서 정한다. */
export interface GenreRepository {
  list(): Promise<components["schemas"]["GenreView"][]>;
}
