/** API 오류. 서버가 보낸 한국어 메시지(ProblemDetail.detail)를 그대로 보여준다. */
export class ApiError extends Error {
  constructor(
    message: string,
    readonly status: number,
    /** 서버가 보낸 오류 본문 (문장 고치기의 problems·warnings 등) */
    readonly body?: unknown,
  ) {
    super(message);
  }
}

