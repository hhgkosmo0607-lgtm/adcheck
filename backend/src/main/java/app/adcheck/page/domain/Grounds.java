package app.adcheck.page.domain;

import java.util.List;
import java.util.Optional;

/**
 * 글을 대조할 근거: 사실 목록과 제품 정보, 그리고 글에 있으면 안 되는 이전 값과 꼭 있어야 하는 고지.
 *
 * @param productTexts 사실 번호 없이 써도 되는 제품 정보 글 (이름·가격·상세 정보, 사용자가 꼭 넣으라고 적은 내용)
 * @param retired      새 값으로 바뀐 이전 값. 글에 남아 있으면 실패
 * @param notices      요청한 필수 고지. 글에 없으면 실패. 코드가 붙인 고지 블록은 숫자·낱말 검사를 하지 않는다
 * @param ingredients  지금 사실로 만든 전성분 목록 ({@link PageAssembly#ingredientList}의 글). 전성분 구역의 글이 이것과 다르면 실패.
 *                     비어 있으면 전성분이 없는 것이다. null이면 대조하지 않는다 (상세페이지가 아닌 검수)
 */
public record Grounds(List<Fact> facts, List<String> productTexts, List<RetiredValue> retired, List<String> notices, List<String> ingredients) {

	public Grounds {
		ingredients = ingredients == null ? null : List.copyOf(ingredients);
		facts = facts == null ? List.of() : List.copyOf(facts);
		productTexts = productTexts == null ? List.of() : productTexts.stream().filter(t -> t != null && !t.isBlank()).toList();
		retired = retired == null ? List.of() : retired.stream().filter(r -> r != null && !r.content().isBlank()).toList();
		notices = notices == null ? List.of() : notices.stream().filter(n -> n != null && !n.isBlank()).map(String::strip).toList();
	}

	/** 전성분을 대조하지 않는 근거 */
	public Grounds(List<Fact> facts, List<String> productTexts, List<RetiredValue> retired, List<String> notices) {
		this(facts, productTexts, retired, notices, null);
	}

	/** 이전 값도 고지도 없는 근거 */
	public Grounds(List<Fact> facts, List<String> productTexts) {
		this(facts, productTexts, null, null, null);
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
