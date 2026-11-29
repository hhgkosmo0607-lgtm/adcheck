package app.adcheck.catalog.application.port;

import java.util.List;
import app.adcheck.shared.domain.ai.LlmUsage;

/** 판매 페이지 원문에서 후기 후보만 뽑는다. */
public interface ReviewSuggesterAi {
    record Suggested(List<String> quotes, List<LlmUsage> usages) { }
    class Failed extends RuntimeException {
        private final List<LlmUsage> usages;
        public Failed(RuntimeException cause, List<LlmUsage> usages) { super(cause); this.usages = List.copyOf(usages); }
        public List<LlmUsage> usages() { return usages; }
    }
    Suggested suggest(String page);
}
