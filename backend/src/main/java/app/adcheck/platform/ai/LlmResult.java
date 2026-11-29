package app.adcheck.platform.ai;

import app.adcheck.shared.domain.ai.LlmUsage;

public record LlmResult(String text, LlmUsage usage) {
}
