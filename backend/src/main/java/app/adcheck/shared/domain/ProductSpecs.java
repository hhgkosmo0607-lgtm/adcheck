package app.adcheck.shared.domain;

import java.util.List;

import app.adcheck.shared.domain.error.BadRequestException;

/**
 * 제품 상세 정보: 용량·무게·크기·소재·구성품·관리법처럼 "항목·내용" 줄 목록. 제품에 저장해 다음 광고에도 쓴다.
 * 혼합형 상세 카드는 이 값을 입력한 그대로 표로 그린다 (AI가 바꾸거나 더하지 않는다).
 */
public record ProductSpecs(List<SpecLine> lines) {

	public static final int MAX_LINES = 6;
	public static final int LABEL_MAX = 20;
	public static final int VALUE_MAX = 40;
	public static final ProductSpecs NONE = new ProductSpecs(List.of());

	/** 표의 한 줄. 앞뒤 빈칸은 지운다. */
	public record SpecLine(String label, String value) {
		public SpecLine {
			label = label == null ? "" : label.strip();
			value = value == null ? "" : value.strip();
		}
	}

	public ProductSpecs {
		lines = lines == null ? List.of() : List.copyOf(lines);
		if (lines.size() > MAX_LINES) throw new BadRequestException("상세 정보는 " + MAX_LINES + "줄까지 적을 수 있어요");
		for (var line : lines) {
			if (line.label().isEmpty() || line.value().isEmpty()) throw new BadRequestException("상세 정보의 항목과 내용을 모두 적어주세요");
			if (length(line.label()) > LABEL_MAX) throw new BadRequestException("상세 정보 항목은 " + LABEL_MAX + "자까지예요: " + line.label());
			if (length(line.value()) > VALUE_MAX) throw new BadRequestException("상세 정보 내용은 " + VALUE_MAX + "자까지예요: " + line.label());
		}
	}

	/** 한 줄 이상 있는지. (isEmpty로 두면 JSON에 empty 값이 함께 저장된다) */
	public boolean hasLines() {
		return !lines.isEmpty();
	}

	/** 저장 값이 없으면(예전 제품·예전 브리프) 빈 목록. */
	public static ProductSpecs orNone(ProductSpecs specs) {
		return specs == null ? NONE : specs;
	}

	private static int length(String text) {
		return text.codePointCount(0, text.length());
	}
}
