package app.briefly.dev;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;

import app.briefly.platform.ai.LlmCall;
import app.briefly.platform.ai.LlmClient;
import app.briefly.platform.ai.LlmException;
import app.briefly.platform.ai.LlmResult;
import app.briefly.shared.domain.ai.LlmUsage;

/**
 * 개발 서버 전용: AI 호출을 폴더에 질문 파일로 적고, 누군가 답 파일을 써 줄 때까지 기다린다.
 * 키나 명령줄 없이, 옆에서 일하는 AI 세션이나 사람이 답을 적어 실제 흐름(사실 잠금·검수·그리기)을 확인할 때 쓴다.
 * 질문: `질문-번호.md` (지시문과 입력), 답: `답-번호.txt`. `briefly.llm.mailbox-dir`가 정해져 있을 때만 켜진다.
 */
class MailboxLlmClient implements LlmClient {
	private static final long WAIT_MS = 15 * 60 * 1000L;
	private final Path dir;
	private final AtomicInteger count = new AtomicInteger();

	MailboxLlmClient(Path dir) {
		this.dir = dir;
	}

	@Override
	public LlmResult complete(LlmCall call) {
		long start = System.currentTimeMillis();
		int n = count.incrementAndGet();
		try {
			Files.createDirectories(dir);
			Path answer = dir.resolve("답-" + n + ".txt");
			Files.deleteIfExists(answer);
			Files.writeString(dir.resolve("질문-" + n + ".md"), "# 단계: " + call.stage() + (call.json() ? " (JSON 객체 하나로 답)" : "")
					+ "\n\n## 지시문\n\n" + call.system() + "\n\n## 입력\n\n" + call.user()
					+ (call.schema() == null ? "" : "\n\n## 답의 모양 (JSON 스키마)\n\n" + call.schema()) + "\n", StandardCharsets.UTF_8);
			while (System.currentTimeMillis() - start < WAIT_MS) {
				if (Files.exists(answer)) {
					Thread.sleep(300);
					String text = Files.readString(answer, StandardCharsets.UTF_8);
					return new LlmResult(text, new LlmUsage(call.stage(), "mailbox", 0, 0, 0, BigDecimal.ZERO,
							System.currentTimeMillis() - start));
				}
				Thread.sleep(1000);
			}
			throw new LlmException(LlmException.Kind.UNAVAILABLE, "답 파일을 기다리다 시간이 지났습니다");
		} catch (IOException e) {
			throw new LlmException(LlmException.Kind.UNAVAILABLE, "질문 파일을 쓰지 못했습니다");
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new LlmException(LlmException.Kind.UNAVAILABLE, "기다리다 중단됐습니다");
		}
	}
}
