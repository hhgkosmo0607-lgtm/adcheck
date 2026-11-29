package app.adcheck.catalog.adapter.out.ai;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.springframework.stereotype.Component;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import app.adcheck.shared.domain.PhotoFocus;

import app.adcheck.catalog.application.port.PhotoKindAi;
import app.adcheck.catalog.domain.Asset;
import app.adcheck.platform.ai.AiUsages;
import app.adcheck.platform.ai.LlmClient;
import app.adcheck.platform.image.ImageShrink;
import app.adcheck.shared.domain.ai.LlmUsage;

/** 사진 한 장의 종류·피사체 위치를 함께 읽는다. 이상한 위치는 버리고 종류는 유지한다. */
@Component
public class PhotoKindSuggester implements PhotoKindAi {
	private final LlmClient llm;
	private final FactPrompts prompts;
	private final JsonMapper mapper;

	public PhotoKindSuggester(LlmClient llm, FactPrompts prompts, JsonMapper mapper) {
		this.llm = llm;
		this.prompts = prompts;
		this.mapper = mapper;
	}

	@Override
	public Judged judge(byte[] bytes, String contentType) {
		var usages = new ArrayList<LlmUsage>();
		try {
			var reply = AiUsages.call(llm, prompts.photoKind(ImageShrink.shrink(bytes, contentType)), usages);
			return parseReply(reply.text(), List.copyOf(usages));
		} catch (RuntimeException e) {
			throw new Failed(e, usages);
		}
	}

	Judged parseReply(String text, List<LlmUsage> usages) {
		if (text == null || !text.stripLeading().startsWith("{")) return new Judged(parse(text), usages);
		try {
			var answer = mapper.readTree(text);
			var kind = parse(answer.path("kind").asString(""));
			return new Judged(kind, kind.isPresent() ? focus(answer.path("focus")) : null, usages);
		} catch (RuntimeException e) {
			return new Judged(Optional.empty(), usages);
		}
	}

	private static PhotoFocus focus(JsonNode node) {
		if (!node.isObject()) return null;
		for (String field : List.of("x", "y", "w", "h")) {
			if (!node.path(field).isNumber()) return null;
		}
		try {
			return new PhotoFocus(node.path("x").asDouble(), node.path("y").asDouble(),
					node.path("w").asDouble(), node.path("h").asDouble());
		} catch (IllegalArgumentException e) {
			return null;
		}
	}

	/** "SCENE", "scene.", "**DETAIL**"처럼 와도 읽는다. 셋 중 둘 이상이 섞이면 쓰지 않는다 */
	static Optional<Asset.Kind> parse(String text) {
		if (text == null) return Optional.empty();
		String upper = text.toUpperCase(Locale.ROOT);
		var found = List.of(Asset.Kind.PRODUCT, Asset.Kind.DETAIL, Asset.Kind.SCENE).stream()
				.filter(k -> upper.matches("(?s).*\\b" + k.name() + "\\b.*")).toList();
		return found.size() == 1 ? Optional.of(found.getFirst()) : Optional.empty();
	}
}
