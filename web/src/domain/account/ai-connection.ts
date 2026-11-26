/** 연결 상태와 결과 안내. 키 원문은 화면 계약에 없다. */
export type AiConnection = {
  provider?: string; status?: string; keyLast4?: string;
  connectedAt?: string; lastUsedAt?: string;
};

export const aiConnectionDescription = "OpenRouter 계정을 연결하면 광고 만들기에 내 OpenRouter 크레딧을 써요. 연결하지 않으면 Briefly 기본 AI로 만들어요.";

export function aiConnectionView(connections: AiConnection[]) {
  const connection = connections.find(c => c.provider === "OPENROUTER");
  const attention = connection?.status === "NEEDS_ATTENTION";
  return {
    connected: !!connection,
    title: connection ? `${attention ? "확인 필요" : "연결됨"} (키 끝 4자리 …${connection.keyLast4 ?? "****"})` : "연결하지 않음",
    guidance: attention ? "OpenRouter 키나 크레딧을 확인하고 다시 연결해 주세요. 지금은 Briefly 기본 AI로 만들어요." : null,
  };
}

export function aiConnectionResult(result: string | null, message: string | null): string | null {
  switch (result) {
    case "ok": return "OpenRouter 계정을 연결했어요.";
    case "cancelled": return "연결을 취소했어요.";
    case "error": return message || "연결하지 못했어요. 다시 연결해 주세요.";
    default: return null;
  }
}
