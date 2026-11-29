package app.adcheck.catalog.application.port;

import java.util.List;
import app.adcheck.shared.domain.ProductSpecs.SpecLine;
import app.adcheck.shared.domain.ai.LlmUsage;

/** 원문에 있는 상세 정보 쌍만 찾는다. */
public interface SpecSuggesterAi {
    record Suggested(List<SpecLine> lines, List<LlmUsage> usages) { }
    class Failed extends RuntimeException {
        private final List<LlmUsage> usages;
        public Failed(RuntimeException cause, List<LlmUsage> usages) { super(cause); this.usages = List.copyOf(usages); }
        public List<LlmUsage> usages() { return usages; }
    }
    Suggested suggest(String page);
}
