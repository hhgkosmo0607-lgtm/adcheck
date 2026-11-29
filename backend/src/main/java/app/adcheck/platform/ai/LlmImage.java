package app.adcheck.platform.ai;

/** AI에 함께 보내는 이미지 (작게 줄인 것). */
public record LlmImage(byte[] bytes, String contentType) {
}
