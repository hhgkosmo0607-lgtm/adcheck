package app.briefly.ad.domain.context;

import java.util.UUID;
import java.util.regex.Pattern;

/**
 * 사실 목록의 한 줄. AI는 브랜드 사실을 이 번호(code)로만 쓴다.
 *
 * @param evidence 근거. 없으면 이 사실을 핵심 메시지로 쓸 수 없다.
 */
public record AdFact(UUID id, String code, String content, String evidence) {

	public boolean hasEvidence() {
		return evidence != null && !evidence.isBlank();
	}

	/** 숫자 사양·소재 비율·색·크기처럼 그대로는 쓰임이 안 보이는 사실 */
	private static final Pattern SPEC = Pattern.compile(
			"\\d+(?:[.,]\\d+)?\\s*(?:%|cm|mm|m|g|kg|L|l|ml|mL|인치|\\\"|개|종|가지)|원단|소재|컬러|색상|크기|사이즈|무게|길이|너비|깊이|높이");

	/**
	 * 광고 특징 카드에 먼저 쓸 사실인지. 쓰임이 드러나는 사실(포켓·수납·조절·발수 등)이 숫자 사양·소재·색보다 먼저다.
	 * 사양은 상세 정보 표·캡션에서 다룬다.
	 */
	public boolean showsUse() {
		return content == null || !SPEC.matcher(content).find();
	}
}
