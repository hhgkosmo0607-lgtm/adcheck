package app.briefly.catalog.application.port;

import java.util.List;
import app.briefly.shared.domain.ai.LlmUsage;

import app.briefly.ad.domain.context.AdContext;
import app.briefly.catalog.application.port.PhotoReader.Photo;

/** 판매 페이지·사진에서 근거 있는 장점 후보를 찾는다. */
public interface FactSuggesterAi {
	public enum Source {
		/** 판매 페이지 글에 적혀 있음 */
		PAGE,
		/** 사진에서 보임 */
		PHOTO
	}

	/**
	 * warning: 고르기 전에 보여 줄 주의 (없으면 null). 판매 페이지에만 근거가 있는 최상급·효능 표현은
	 * 판매자의 광고 문구일 수 있어 근거 자료를 확인하라고 알린다. 후보에서 빼거나 광고 검사를 바꾸지는 않는다.
	 */
	public record Suggestion(String content, String evidence, Source source, String quote, String warning) {
		public static final String PAGE_CLAIM_WARNING = "판매 페이지 표현이에요. 시험 결과·인증 같은 근거 자료가 있는지 확인하세요";

		public Suggestion(String content, String evidence, Source source, String quote) {
			this(content, evidence, source, quote, null);
		}

		/** 판매 페이지 인용만으로 통과한 최상급·효능 표현이면 경고를 단다 */
		public static Suggestion of(String content, String evidence, Source source, String quote, boolean claim) {
			return new Suggestion(content, evidence, source, quote, source == Source.PAGE && claim ? PAGE_CLAIM_WARNING : null);
		}
	}

	record Suggested(List<Suggestion> suggestions, List<LlmUsage> usages) {}
	class Failed extends RuntimeException {
		private final List<LlmUsage> usages;
		public Failed(RuntimeException cause, List<LlmUsage> usages) { super(cause.getMessage(), cause); this.usages = List.copyOf(usages); }
		public List<LlmUsage> usages() { return usages; }
	}
	Suggested suggest(AdContext ctx, String pageText, List<Photo> photos);
}
