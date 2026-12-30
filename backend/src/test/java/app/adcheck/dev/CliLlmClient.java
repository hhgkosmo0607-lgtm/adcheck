package app.adcheck.dev;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import app.adcheck.platform.ai.LlmCall;
import app.adcheck.platform.ai.LlmClient;
import app.adcheck.platform.ai.LlmException;
import app.adcheck.platform.ai.LlmResult;
import app.adcheck.shared.domain.ai.LlmUsage;

/**
 * 개발 서버 전용: 이 컴퓨터에 로그인한 구독 명령줄(claude·codex)로 AI를 부른다.
 * `adcheck.llm.cli-model`이 `claude/opus`·`codex/모델`처럼 정해져 있을 때만 DevConfig가 고른다.
 * 테스트 소스에만 있어 운영 서버에는 들어가지 않는다. 고객에게 내보내는 호출에는 쓰지 않는다.
 * 명령줄 도구가 자기 지시문을 덧붙이고 JSON 형식·온도를 정할 수 없어, 결과·비용은 API와 같지 않다 (품질 확인용).
 */
class CliLlmClient implements LlmClient {
	private static final Logger log = LoggerFactory.getLogger(CliLlmClient.class);
	private static final long TIMEOUT_SECONDS = 600;

	private final String model;
	private final String other;
	private final JsonMapper mapper = JsonMapper.builder().build();

	/** @param model `claude/opus`처럼 도구/모델 */
	CliLlmClient(String model) {
		this(model, null);
	}

	/**
	 * @param model 글쓰기(기획·문구) 단계에 쓸 도구/모델
	 * @param other 나머지 단계(검수·사진·뽑기·디자인)에 쓸 도구/모델. null이면 model이 다 한다.
	 *              글을 쓴 모델과 다른 모델이 검수한다는 설계(docs/ai-routing.md 1장)를 개발에서 흉내 낸다.
	 */
	CliLlmClient(String model, String other) {
		this.model = model;
		this.other = other;
	}

	@Override
	public LlmResult complete(LlmCall call) {
		return once(call, other == null || call.stage().writing() ? model : other);
	}

	private LlmResult once(LlmCall call, String spec) {
		int slash = spec.indexOf('/');
		if (slash < 0) throw new LlmException(LlmException.Kind.AUTH, "명령줄 모델 이름은 claude/모델 또는 codex/모델입니다");
		String tool = spec.substring(0, slash);
		String name = spec.substring(slash + 1);
		Path dir = null;
		long start = System.currentTimeMillis();
		try {
			dir = Files.createTempDirectory("adcheck-cli-");
			List<Path> images = new ArrayList<>();
			for (int i = 0; i < call.images().size(); i++) {
				var img = call.images().get(i);
				Path p = dir.resolve("photo-" + (i + 1) + (img.contentType().contains("png") ? ".png" : ".jpg"));
				Files.write(p, img.bytes());
				images.add(p);
			}
			dump(call, images);
			LlmResult r = switch (tool) {
				case "claude" -> claude(call, name, dir, images, start);
				case "codex" -> codex(call, name, dir, images, start);
				default -> throw new LlmException(LlmException.Kind.AUTH, "모르는 명령줄 도구: " + tool);
			};
			log.info("CLI stage={} model={} in={} out={} ms={}", call.stage(), r.usage().model(), r.usage().promptTokens(),
					r.usage().completionTokens(), r.usage().durationMs());
			return r;
		} catch (IOException e) {
			throw new LlmException(LlmException.Kind.UNAVAILABLE, "명령줄 AI 실행 실패: " + e.getClass().getSimpleName());
		} finally {
			if (dir != null) deleteQuietly(dir);
		}
	}

	private LlmResult claude(LlmCall call, String model, Path dir, List<Path> images, long start) throws IOException {
		List<String> cmd = new ArrayList<>(List.of("claude", "-p", "--model", model, "--output-format", "json",
				"--system-prompt", call.system(), "--add-dir", dir.toString(),
				"--allowedTools", "Read", "--disallowedTools", "Bash", "Edit", "Write", "WebFetch", "WebSearch", "Task"));
		String out = run(cmd, prompt(call, images), dir);
		JsonNode res = mapper.readTree(out);
		if (res.path("is_error").asBoolean(false)) {
			String msg = res.path("result").asString("");
			throw new LlmException(msg.contains("limit") ? LlmException.Kind.RATE_LIMIT : LlmException.Kind.UNAVAILABLE,
					"Claude 명령줄 오류: " + firstLine(msg));
		}
		String text = res.path("result").asString("");
		if (text.isBlank()) throw new LlmException(LlmException.Kind.BAD_RESPONSE, "빈 응답 (claude " + model + ")");
		JsonNode usage = res.path("usage");
		int in = usage.path("input_tokens").asInt(0) + usage.path("cache_read_input_tokens").asInt(0)
				+ usage.path("cache_creation_input_tokens").asInt(0);
		String actual = res.path("modelUsage").propertyNames().stream().findFirst().orElse("claude-" + model);
		return new LlmResult(text, new LlmUsage(call.stage(), "cli:" + actual, in, usage.path("output_tokens").asInt(0), 0,
				BigDecimal.ZERO, System.currentTimeMillis() - start));
	}

	private LlmResult codex(LlmCall call, String model, Path dir, List<Path> images, long start) throws IOException {
		Path last = dir.resolve("answer.txt");
		List<String> cmd = new ArrayList<>(List.of("codex", "exec", "--json", "-m", model, "-s", "read-only", "--skip-git-repo-check",
				"-C", dir.toString(), "-o", last.toString()));
		for (Path p : images) {
			cmd.add("-i");
			cmd.add(p.toString());
		}
		cmd.add("-");
		String out = run(cmd, "[지시]\n" + call.system() + "\n\n[입력]\n" + prompt(call, List.of()), dir);
		String text = Files.exists(last) ? Files.readString(last, StandardCharsets.UTF_8) : "";
		if (text.isBlank()) {
			boolean limit = out.contains("usage limit");
			throw new LlmException(limit ? LlmException.Kind.RATE_LIMIT : LlmException.Kind.BAD_RESPONSE,
					limit ? "Codex 사용 한도" : "빈 응답 (codex " + model + ")");
		}
		return new LlmResult(text, codexUsage(out, call, model, System.currentTimeMillis() - start));
	}

	/** exec --json의 완료 이벤트만 읽는다. 캐시와 생각 토큰은 각각 입력과 출력에 이미 포함되어 있다. */
	LlmUsage codexUsage(String out, LlmCall call, String model, long duration) {
		for (String line : out.lines().toList()) {
			if (!line.stripLeading().startsWith("{")) continue;
			JsonNode event;
			try {
				event = mapper.readTree(line);
			} catch (JacksonException ignored) {
				// 표준 오류의 경고가 섞여도 답과 다음 이벤트를 버리지 않는다.
				continue;
			}
			if (!"turn.completed".equals(event.path("type").asString(""))) continue;
			JsonNode usage = event.path("usage");
			if (!usage.isObject()) continue;
			JsonNode cached = usage.path("cached_input_tokens");
			return new LlmUsage(call.stage(), "cli:" + model, usage.path("input_tokens").asInt(0),
					usage.path("output_tokens").asInt(0), usage.path("reasoning_output_tokens").asInt(0),
					BigDecimal.ZERO, duration, null, cached.isNumber() ? cached.asInt() : null);
		}
		log.warn("Codex 사용량을 찾지 못했습니다");
		return new LlmUsage(call.stage(), "cli:" + model, 0, 0, BigDecimal.ZERO, duration);
	}

	/** 사진은 파일로 넘기고 순서를 글로 알린다 (Claude는 Read 도구로 본다) */
	/**
	 * 원가를 재려고 ADCHECK_CLI_DUMP_DIR이 있으면 호출마다 지시문(system)과 글(user)을 그대로 남긴다.
	 * 명령줄은 자체 지시문이 더해져 입력 토큰이 부풀므로, 남긴 글로 서비스 지시문의 토큰만 따로 잰다.
	 */
	private static void dump(LlmCall call, List<Path> images) {
		String to = System.getenv("ADCHECK_CLI_DUMP_DIR");
		if (to == null || to.isBlank()) return;
		try {
			Path dir = Files.createDirectories(Path.of(to));
			String name = System.currentTimeMillis() + "-" + call.stage();
			Files.writeString(dir.resolve(name + ".system.txt"), call.system() == null ? "" : call.system());
			Files.writeString(dir.resolve(name + ".user.txt"), prompt(call, images));
		} catch (IOException e) {
			log.warn("명령줄 호출 기록 실패: {}", e.getMessage());
		}
	}

	private static String prompt(LlmCall call, List<Path> images) {
		var s = new StringBuilder(call.user());
		if (!images.isEmpty()) {
			s.append("\n\n[첨부 사진] 아래 파일을 순서대로 열어 보고 답한다 (사진 번호 = 순서):\n");
			for (int i = 0; i < images.size(); i++) s.append(i + 1).append(". ").append(images.get(i)).append('\n');
		}
		if (call.json()) s.append("\n\n답은 설명 없이 JSON 객체 하나만 쓴다.");
		return s.toString();
	}

	/** 서버 환경의 다른 Claude 설정(데스크톱 앱 등)이 섞이지 않게 ANTHROPIC_·CLAUDE_ 변수를 빼고 실행한다 */
	private static String run(List<String> cmd, String stdin, Path dir) throws IOException {
		var pb = new ProcessBuilder(cmd).directory(dir.toFile()).redirectErrorStream(true);
		// 이 세션의 값은 넘기지 않는다. 어느 구독 계정으로 부를지(CLAUDE_CONFIG_DIR)만 남긴다
		pb.environment().keySet().removeIf(k -> (k.startsWith("ANTHROPIC") || k.startsWith("CLAUDE")) && !k.equals("CLAUDE_CONFIG_DIR"));
		Process p = pb.start();
		try (var w = p.outputWriter(StandardCharsets.UTF_8)) {
			w.write(stdin);
		}
		try {
			byte[] bytes = p.getInputStream().readAllBytes();
			if (!p.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
				p.destroyForcibly();
				throw new LlmException(LlmException.Kind.UNAVAILABLE, "명령줄 AI 시간 초과");
			}
			String out = new String(bytes, StandardCharsets.UTF_8);
			// claude는 설정 경고 줄을 앞에 찍을 수 있다: JSON은 첫 '{'부터
			int brace = cmd.getFirst().equals("claude") ? out.indexOf('{') : 0;
			return brace > 0 ? out.substring(brace) : out;
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			p.destroyForcibly();
			throw new LlmException(LlmException.Kind.UNAVAILABLE, "명령줄 AI 중단");
		}
	}

	private static String firstLine(String s) {
		int nl = s.indexOf('\n');
		return nl < 0 ? s : s.substring(0, nl);
	}

	private static void deleteQuietly(Path dir) {
		try (var files = Files.walk(dir)) {
			files.sorted((a, b) -> b.getNameCount() - a.getNameCount()).forEach(f -> f.toFile().delete());
		} catch (IOException ignored) {
			// 임시 폴더라 남아도 괜찮다
		}
	}
}
