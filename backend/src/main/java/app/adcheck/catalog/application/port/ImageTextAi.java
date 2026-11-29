package app.adcheck.catalog.application.port;

import java.util.List;

import app.adcheck.shared.domain.ai.LlmUsage;

/**
 * 이미지로 된 쪽(사진 파일, 스캔한 PDF 쪽)에 적힌 글자를 AI가 그대로 옮겨 적는다.
 * 옮긴 글은 보통 문서의 글처럼 사실 뽑기에 들어가고, 거기서 뽑은 사실은 이 글과 인용을 대조한다.
 */
public interface ImageTextAi {

	Read read(String fileName, String locator, byte[] image, String contentType);

	/**
	 * @param text   이미지에서 읽은 글. 글자가 없으면 빈 글
	 * @param usages 이 호출의 사용량 줄 전부 (예비로 넘기기 전에 실패한 시도 포함). 실패 예외는 UsageCarrying으로 줄을 지닌다
	 */
	record Read(String text, List<LlmUsage> usages) {
		public Read {
			usages = List.copyOf(usages);
		}
	}
}
