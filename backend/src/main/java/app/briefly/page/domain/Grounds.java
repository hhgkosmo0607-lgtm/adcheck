package app.briefly.page.domain;

import java.util.List;
import java.util.Optional;

/**
 * 글을 대조할 근거: 사실 목록과 제품 정보.
 *
 * @param productTexts 사실 번호 없이 써도 되는 제품 정보 글 (이름·가격·상세 정보, 사용자가 꼭 넣으라고 적은 내용)
 */
public record Grounds(List<Fact> facts, List<String> productTexts) {

	public Grounds {
		facts = facts == null ? List.of() : List.copyOf(facts);
		productTexts = productTexts == null ? List.of() : productTexts.stream().filter(t -> t != null && !t.isBlank()).toList();
	}

	public Optional<Fact> fact(String code) {
		return facts.stream().filter(f -> f.code() != null && f.code().equals(code)).findFirst();
	}

	/** 번호로 고른 사실들. 목록에 없는 번호는 건너뛴다 */
	public List<Fact> cited(List<String> codes) {
		return codes.stream().map(this::fact).flatMap(Optional::stream).toList();
	}

	/** 제품 정보(이름·상세 정보 등)에 그 낱말이 있는지. 제품 이름에 든 "최고급" 같은 말은 근거 없이도 쓸 수 있다 */
	public boolean productSays(String word) {
		return productTexts.stream().anyMatch(t -> t.contains(word));
	}
}
