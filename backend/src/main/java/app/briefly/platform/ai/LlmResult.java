package app.briefly.platform.ai;

import app.briefly.shared.domain.ai.LlmUsage;

public record LlmResult(String text, LlmUsage usage) {
}
