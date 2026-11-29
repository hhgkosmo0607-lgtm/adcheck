package app.adcheck.support;

import java.math.BigDecimal;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import app.adcheck.shared.domain.ai.LlmUsage;
import app.adcheck.shared.domain.ai.Stage;
import app.adcheck.platform.ai.LlmCall;
import app.adcheck.platform.ai.LlmClient;
import app.adcheck.platform.ai.LlmResult;

/** 단계별로 정해둔 응답을 차례로 돌려주는 가짜 AI. 받은 호출은 calls에 남는다. */
public class ScriptedLlmClient implements LlmClient {

	private final Map<Stage, Deque<String>> responses = new EnumMap<>(Stage.class);
	public final List<LlmCall> calls = new ArrayList<>();

	public ScriptedLlmClient on(Stage stage, String... texts) {
		responses.computeIfAbsent(stage, s -> new ArrayDeque<>()).addAll(List.of(texts));
		return this;
	}

	@Override
	public LlmResult complete(LlmCall call) {
		calls.add(call);
		Deque<String> q = responses.get(call.stage());
		if (q == null || q.isEmpty()) throw new IllegalStateException("준비된 응답 없음: " + call.stage());
		String text = q.size() == 1 ? q.peek() : q.poll();
		return new LlmResult(text, new LlmUsage(call.stage(), "test/scripted", 10, 10, new BigDecimal("0.001"), 1));
	}

	public long count(Stage stage) {
		return calls.stream().filter(c -> c.stage() == stage).count();
	}
}
