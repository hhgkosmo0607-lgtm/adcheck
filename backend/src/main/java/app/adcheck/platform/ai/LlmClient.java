package app.adcheck.platform.ai;

public interface LlmClient {

	LlmResult complete(LlmCall call);
}
