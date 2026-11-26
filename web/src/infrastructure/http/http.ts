/** 서버에 닿지 못함 (꺼져 있음·재시작 중·네트워크 끊김). 브라우저 영어 메시지 대신 안내 문구를 보여준다. */
export class OfflineError extends Error {
  constructor() {
    super("서버에 연결할 수 없습니다. 잠시 뒤 다시 시도해주세요");
  }
}

/** fetch가 네트워크 단계에서 실패하면 TypeError("Failed to fetch")를 던진다. */
export function toOffline(e: unknown): unknown {
  return e instanceof TypeError ? new OfflineError() : e;
}

export async function request(input: string, init?: RequestInit): Promise<Response> {
  try {
    return await fetch(input, init);
  } catch (e) {
    throw toOffline(e);
  }
}
