package app.adcheck.dev;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import app.adcheck.platform.ai.LlmCall;
import app.adcheck.shared.domain.ai.Stage;

class CliLlmClientTest {
	private final CliLlmClient client = new CliLlmClient("codex/sample");
	private final LlmCall call = LlmCall.json(Stage.REVIEW, "", "");

	@Test
	void readsCompletedTurnUsageWithoutCountingCachedInputTwice() {
		var usage = client.codexUsage("""
				WARNING: startup message
				{"type":"thread.started","thread_id":"abc"}
				{"type":"turn.started"}
				{"type":"item.completed","item":{"type":"agent_message","text":"결과"}}
				{"type":"turn.completed","usage":{"input_tokens":17500,"cached_input_tokens":12000,"output_tokens":378,"reasoning_output_tokens":58}}
				""", call, "sample", 75);
		assertThat(usage.promptTokens()).isEqualTo(17500);
		assertThat(usage.completionTokens()).isEqualTo(378);
		assertThat(usage.reasoningTokens()).isEqualTo(58);
		assertThat(usage.cacheReadTokens()).isEqualTo(12000);
	}

	@Test
	void ignoresMessageTextAndMalformedLines() {
		var usage = client.codexUsage("""
				{bad line
				{"type":"item.completed","item":{"type":"agent_message","text":"tokens used 123"}}
				{"type":"turn.completed","usage":{"input_tokens":420,"output_tokens":33}}
				""", call, "sample", 75);
		assertThat(usage.promptTokens()).isEqualTo(420);
		assertThat(usage.completionTokens()).isEqualTo(33);
		assertThat(usage.cacheReadTokens()).isNull();
	}
}
