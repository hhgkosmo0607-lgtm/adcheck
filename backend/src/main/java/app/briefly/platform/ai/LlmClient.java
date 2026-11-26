package app.briefly.platform.ai;

public interface LlmClient {

	LlmResult complete(LlmCall call);
}
