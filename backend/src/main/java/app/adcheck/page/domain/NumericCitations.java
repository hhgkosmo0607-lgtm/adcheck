package app.adcheck.page.domain;

import java.util.List;
import java.util.regex.Pattern;

import app.adcheck.shared.domain.number.NumberReader;

/** 블록 전체가 가격이나 규격 한 가지일 때만 근거를 좁힌다. 다른 설명이나 조건이 섞이면 원래 번호를 지킨다. */
public final class NumericCitations {
	private static final Pattern LABEL = Pattern.compile(
			"(?:제품|상품)?(가격|판매가|무게|중량|용량|내용량|가로|세로|높이|길이|두께|폭|할인율|열량|보증기간|사용기간)(?:은|는|이|가)?[:：]?");
	private static final Pattern PRICE_WORD = Pattern.compile("가격|판매가|정가|소비자가|할인가|₩");
	private static final Pattern END = Pattern.compile("(?:입니다|이에요|예요|이다)?[.!。]?");
	private final NumberReader numbers;
	private final Grounds grounds;

	public NumericCitations(NumberReader numbers, Grounds grounds) {
		this.numbers = numbers;
		this.grounds = grounds;
	}

	/** 기존 글 조회·편집에서도 문장이나 구역을 빼지 않고 근거만 대조한다. */
	public PageDraft correct(PageDraft draft) {
		return new PageDraft(draft.title(), draft.sections().stream().map(section -> section.kind().filledByCode() ? section
				: section.withBlocks(section.blocks().stream().map(this::correct).toList())).toList());
	}

	Block correct(Block block) {
		if (block.type().notice() || block.factIds().isEmpty()) return block;
		var claim = claim(block.text());
		if (claim == null) return block;
		var cited = grounds.cited(block.factIds());
		if (cited.size() != block.factIds().size()) return block; // 없는 번호는 기존 검사가 잡는다

		// 근거 문장까지 보고 같은 수치가 있으면 보존한다. 다른 번호로 바꿀 때는 사실 본문의 항목까지 맞아야 한다.
		var matching = cited.stream().filter(f -> maySupport(f, claim)).map(Fact::code).toList();
		if (!matching.isEmpty()) return new Block(block.type(), block.text(), matching);
		// 규격은 제품 정보에도 없는 값이면 기존 잠금 규칙대로 원래 인용과 대조한다.
		boolean inProduct = numbers.values(grounds.productTexts()).contains(claim.key());
		if (!claim.label().equals("가격") && !inProduct) return block;
		var facts = grounds.product() == null ? grounds.facts() : grounds.product().facts();
		var candidates = facts.stream().filter(f -> claim.equals(claim(f.content()))).map(Fact::code).toList();
		if (candidates.size() == 1) return new Block(block.type(), block.text(), candidates);
		// 제품 가격 자체가 근거인 경우에는 임의로 다른 번호를 붙이지 않는다.
		if (claim.label().equals("가격") && inProduct)
			return new Block(block.type(), block.text(), List.of());
		return block;
	}

	private boolean maySupport(Fact fact, Claim claim) {
		var values = numbers.checked(fact.text());
		if (values.stream().anyMatch(v -> v.key().equals(claim.key()))) return true;
		// '판매가 39000'처럼 단위가 없어 금액을 읽지 못한 근거는 틀렸다고 단정하지 않는다.
		return claim.label().equals("가격") && PRICE_WORD.matcher(fact.text()).find()
				&& values.stream().noneMatch(v -> v.unit().equals("원"));
	}

	private record Claim(String label, String key) {
	}

	private Claim claim(String text) {
		var product = grounds.product();
		if (product != null && product.name() != null && !product.name().isBlank() && text.startsWith(product.name()))
			text = text.substring(product.name().length()).stripLeading().replaceFirst("^(의|은|는)\\s*", "");
		var readings = numbers.read(text);
		if (readings.size() != 1 || !readings.getFirst().checked()) return null;
		var value = readings.getFirst();
		if (!END.matcher(text.substring(value.start() + value.text().length()).strip()).matches()) return null;
		String prefix = text.substring(0, value.start()).replaceAll("\\s+", "");
		if (prefix.isEmpty() && value.unit().equals("원")) return new Claim("가격", value.key());
		var match = LABEL.matcher(prefix);
		if (!match.matches()) return null;
		String label = match.group(1).equals("판매가") ? "가격" : match.group(1);
		if (label.equals("가격") != value.unit().equals("원")) return null;
		return new Claim(label, value.key());
	}
}
