package app.briefly.ad.domain;

import java.util.List;

/**
 * 빈 항목을 버튼으로 되묻는 질문.
 *
 * @param allowFreeText 버튼 외에 직접 입력도 받는지 (근거 입력 등)
 */
public record BriefQuestion(BriefField field, String prompt, List<Option> options, boolean allowFreeText) {
	public BriefQuestion {
		options = options == null ? null : List.copyOf(options);
	}

	public record Option(String value, String label, boolean recommended) {
	}
}
