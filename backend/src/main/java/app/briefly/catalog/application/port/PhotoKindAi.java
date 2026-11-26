package app.briefly.catalog.application.port;

import java.util.List;
import java.util.Optional;

import app.briefly.catalog.domain.Asset;
import app.briefly.shared.domain.ai.LlmUsage;
import app.briefly.shared.domain.PhotoFocus;

/** 사진 한 장을 보고 종류(PRODUCT 제품 전체·DETAIL 디테일·SCENE 사용 장면)를 붙인다. */
public interface PhotoKindAi {
	/** @param kind 알아들을 수 없는 답이면 비어 있다 */
	record Judged(Optional<Asset.Kind> kind, PhotoFocus focus, List<LlmUsage> usages) {
		public Judged(Optional<Asset.Kind> kind, List<LlmUsage> usages) { this(kind, null, usages); }
	}

	class Failed extends RuntimeException {
		private final List<LlmUsage> usages;
		public Failed(RuntimeException cause, List<LlmUsage> usages) { super(cause); this.usages = List.copyOf(usages); }
		public List<LlmUsage> usages() { return usages; }
	}

	Judged judge(byte[] bytes, String contentType);
}
