package app.adcheck.page.domain;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

import app.adcheck.shared.domain.ProductSpecs;
import app.adcheck.shared.domain.number.KoreanNumbers;
import app.adcheck.shared.domain.number.NumberReader;

/**
 * AI가 쓴 글을 글 종류에 맞게 정리한다: 구역 순서 맞추기, 제품 정보로 채우는 구역(상세 정보·구매 안내) 만들기, 사진 붙이기.
 */
public final class PageAssembly {

	private PageAssembly() {
	}

	/**
	 * 코드가 채우는 구역의 재료.
	 *
	 * @param price 화면에 보일 가격 글 ("29,000원"). 없을 수 있다
	 * @param facts 고른 확정 사실. 이전 번호로 대조하기 위한 사본은 제외한다
	 */
	public record Product(String name, String price, String salesUrl, ProductSpecs specs, List<Fact> facts) {
		public Product {
			specs = ProductSpecs.orNone(specs);
			facts = facts == null ? List.of() : List.copyOf(facts);
		}

		public Product(String name, String price, String salesUrl, ProductSpecs specs) {
			this(name, price, salesUrl, specs, null);
		}
	}

	/** 의류 사이즈 표로 옮길 상세 정보 줄의 항목 이름 (이 낱말이 들어 있으면) */
	private static final List<String> SIZE_WORDS = List.of("사이즈", "치수", "총장", "기장", "가슴", "어깨", "허리", "엉덩이", "허벅지",
			"밑위", "밑단", "소매", "암홀", "팔길이", "둘레", "단면", "모델");
	private static final String INGREDIENT_WORD = "전성분";
	/** 구분자 없이 이런 말이 들어 있으면 성분 목록이 아니라 전성분에 대한 말이다 ("전성분 검사 완료") */
	private static final List<String> NOT_INGREDIENT_WORDS = List.of("검사", "확인", "완료", "공개", "표기", "무첨가");
	/** "전성분" 뒤에 구분자가 있으면 그 뒤가 목록이다 */
	private static final Pattern INGREDIENT_SEPARATED = Pattern.compile("^\\s*[:：\\-]\\s*(.*)$", Pattern.DOTALL);

	/** 일반 구성으로 정리한다 */
	public static PageDraft arrange(PageKind kind, PageDraft written, Product product, boolean includePrice, List<UUID> photos) {
		return arrange(kind, PageCategory.GENERAL, written, product, includePrice, photos);
	}

	/**
	 * 업종 구성에 맞게 정리한다. 상세페이지는 업종 구성에 없는 구역을 빼고, 코드가 채우는 구역을 만들고, 업종 구성의 순서로 놓는다.
	 *
	 * @param photos 제품 사진 (대표 사진이 맨 앞). 대표 구역이 첫 사진을, 특징 구역이 남은 사진을 차례로 받는다
	 */
	public static PageDraft arrange(PageKind kind, PageCategory category, PageDraft written, Product product, boolean includePrice,
			List<UUID> photos) {
		var layout = PageCategory.orGeneral(category);
		var sections = new ArrayList<Section>();
		for (Section section : written.sections()) {
			// AI가 써도 되는 구역만 남긴다. 상세 정보·구매 안내 같은 구역은 아래에서 코드가 만든다
			if (layout.allows(kind, section.kind()) && !section.kind().filledByCode()) sections.add(section.withPhoto(null));
		}
		if (kind.rendered()) {
			var copied = layout.copiedSections();
			var sizes = new ArrayList<ProductSpecs.SpecLine>();
			var rest = new ArrayList<ProductSpecs.SpecLine>();
			for (var line : product.specs().lines()) {
				if (layout.allows(kind, SectionKind.SIZE) && sizeLine(line.label())) sizes.add(line);
				else if (copied.stream().noneMatch(k -> matchesSpec(k, line.label()))) rest.add(line);
			}
			if (!sizes.isEmpty()) sections.add(table(SectionKind.SIZE, sizes));
			for (SectionKind target : copied) {
				var blocks = copiedBlocks(target, product);
				if (!blocks.isEmpty()) sections.add(new Section(target, target.label(), null, blocks));
			}
			if (!rest.isEmpty()) sections.add(table(SectionKind.SPECS, rest));
			sections.add(purchase(product, includePrice));
		}
		sections.sort(Comparator.comparingInt(section -> layout.rank(kind, section.kind())));
		return placePhotos(new PageDraft(written.title(), sections), photos);
	}

	/** 사실 잠금에서 구역이 빠지는 블로그는 마지막에 남은 구역을 기준으로 배치한다. */
	public static PageDraft placePhotos(PageDraft draft, List<UUID> photos) {
		if (photos.isEmpty()) return draft;
		var sections = new ArrayList<>(draft.sections());
		int next = 0;
		for (int i = 0; i < sections.size() && next < photos.size(); i++) {
			if (sections.get(i).kind().takesPhoto()) sections.set(i, sections.get(i).withPhoto(photos.get(next++)));
		}
		return new PageDraft(draft.title(), sections);
	}

	/** 사이즈 표로 옮길 줄인지. "모델명"·"모델 번호"는 치수가 아니라 상세 정보에 남긴다 */
	private static boolean sizeLine(String label) {
		String plain = label.replace(" ", "");
		if (plain.contains("모델명") || plain.contains("모델번호")) return false;
		return SIZE_WORDS.stream().anyMatch(plain::contains);
	}

	private static boolean matchesSpec(SectionKind kind, String label) {
		return kind == SectionKind.INGREDIENT_LIST ? ingredientLabel(label) : kind.matchesFoodLabel(label);
	}

	/** 식품은 머리말까지 포함한 사실 원문을 한 줄씩 옮긴다. 구역마다 따로 상세 정보로 대체한다. */
	static List<Block> copiedBlocks(SectionKind kind, Product product) {
		if (kind == SectionKind.INGREDIENT_LIST) return ingredientList(product);
		var facts = product.facts().stream().filter(f -> kind.matchesFoodLabel(f.content().stripLeading()))
				.map(f -> Block.text(f.content(), List.of(f.code()))).toList();
		return facts.isEmpty() ? fromSpecs(kind, product) : facts;
	}

	private static List<Block> fromSpecs(SectionKind kind, Product product) {
		return product.specs().lines().stream().filter(line -> matchesSpec(kind, line.label()))
				.map(line -> Block.text(line.value())).toList();
	}

	/**
	 * 전성분 구역의 블록: 사실 목록에서 전성분 목록인 첫 사실을 고치지 않고 옮긴다 (그 사실 번호를 단다).
	 * 그런 사실이 없으면 상세 정보의 "전성분" 줄을 쓴다. 둘 다 없으면 비어 있다 (구역을 만들지 않는다).
	 * 만들 때와 검수할 때 같은 이 함수로 목록을 만든다.
	 */
	public static List<Block> ingredientList(Product product) {
		for (Fact fact : product.facts()) {
			var list = ingredientsOf(fact.content());
			if (list.isPresent()) return List.of(Block.text(list.get(), List.of(fact.code())));
		}
		return fromSpecs(SectionKind.INGREDIENT_LIST, product);
	}

	/**
	 * 전성분 목록으로 볼 사실이면 "전성분" 머리를 뗀 목록. "전성분" 뒤에 구분자(: ： -)가 있으면 목록이다.
	 * 구분자가 없으면 성분이 아닌 말(검사·확인·완료·공개·표기·무첨가)이 들어 있을 때만 뺀다 ("전성분 정제수"는 목록, "전성분 검사 완료"는 아니다).
	 */
	static Optional<String> ingredientsOf(String content) {
		String text = content == null ? "" : content.strip();
		if (!text.startsWith(INGREDIENT_WORD)) return Optional.empty();
		String rest = text.substring(INGREDIENT_WORD.length());
		var separated = INGREDIENT_SEPARATED.matcher(rest);
		String list = separated.matches() ? separated.group(1).strip() : aboutIngredients(rest) ? "" : rest.strip();
		return list.isEmpty() ? Optional.empty() : Optional.of(list);
	}

	/** 상세 정보에서 전성분 구역으로 옮길 줄인지. "전성분 검사"처럼 전성분에 대한 항목은 상세 정보에 남긴다 */
	static boolean ingredientLabel(String label) {
		return label.contains(INGREDIENT_WORD) && !aboutIngredients(label);
	}

	private static boolean aboutIngredients(String text) {
		return NOT_INGREDIENT_WORDS.stream().anyMatch(text::contains);
	}

	/**
	 * 필수 고지를 마지막 구역에 안내 블록으로 붙인다. AI가 쓰지 않고 코드가 붙이므로 문구가 요청 그대로 들어간다.
	 * 블로그는 마무리 구역의 끝에, 상세페이지는 구매 안내 구역의 맨 앞(제품·가격 표 위)에 놓는다. 그 구역이 없으면 만든다.
	 * 이미 같은 고지 블록이 있으면 다시 붙이지 않는다.
	 */
	public static PageDraft withNotices(PageKind kind, PageDraft draft, List<String> notices) {
		if (notices == null || notices.isEmpty()) return draft;
		SectionKind home = kind.rendered() ? SectionKind.PURCHASE : SectionKind.CLOSING;
		int at = -1;
		for (int i = 0; i < draft.sections().size(); i++) {
			if (draft.sections().get(i).kind() == home) at = i;
		}
		List<Block> existing = at < 0 ? List.of() : draft.sections().get(at).blocks();
		var added = notices.stream().filter(n -> existing.stream().noneMatch(b -> b.type().notice() && b.text().equals(n.strip())))
				.map(BlockType::noticeOf).toList();
		if (added.isEmpty()) return draft;
		var blocks = new ArrayList<Block>();
		if (kind.rendered()) blocks.addAll(added);
		blocks.addAll(existing);
		if (!kind.rendered()) blocks.addAll(added);
		if (at >= 0) return draft.withSection(at, draft.sections().get(at).withBlocks(blocks));
		var sections = new ArrayList<>(draft.sections());
		sections.add(new Section(home, null, null, blocks));
		return new PageDraft(draft.title(), sections);
	}

	/**
	 * 가격 넣기를 고른 블로그 글에 가격이 없으면 마무리 구역 끝에 "가격: 39,000원" 한 줄을 붙인다.
	 * AI에 가격을 쓰라고 하지만 빠뜨릴 수 있어서 코드가 맞춘다. 표기가 달라도 같은 값이 글에 있으면 붙이지 않는다.
	 * 상세페이지는 구매 안내 표에 가격이 들어가므로 건드리지 않는다.
	 */
	public static PageDraft withPrice(PageKind kind, PageDraft draft, String price, boolean includePrice) {
		if (kind.rendered() || !includePrice || price == null || price.isBlank() || draft.sections().isEmpty()) return draft;
		var reader = new KoreanNumbers();
		var wanted = reader.read(price).stream().map(NumberReader.Reading::key).toList();
		if (wanted.isEmpty()) return draft;
		boolean present = draft.sections().stream().flatMap(s -> s.blocks().stream())
				.anyMatch(b -> reader.read(b.text()).stream().anyMatch(r -> wanted.contains(r.key())));
		if (present) return draft;
		Block line = Block.text("가격: " + price.strip());
		int at = -1;
		for (int i = 0; i < draft.sections().size(); i++) {
			if (draft.sections().get(i).kind() == SectionKind.CLOSING) at = i;
		}
		if (at < 0) {
			var sections = new ArrayList<>(draft.sections());
			sections.add(new Section(SectionKind.CLOSING, null, null, List.of(line)));
			return new PageDraft(draft.title(), sections);
		}
		var blocks = new ArrayList<>(draft.sections().get(at).blocks());
		// 안내(필수 고지)가 있으면 그 앞에 둔다
		int pos = blocks.size();
		while (pos > 0 && blocks.get(pos - 1).type().notice()) pos--;
		blocks.add(pos, line);
		return draft.withSection(at, draft.sections().get(at).withBlocks(blocks));
	}

	private static Section table(SectionKind kind, List<ProductSpecs.SpecLine> lines) {
		return new Section(kind, kind.label(), null, lines.stream().map(line -> BlockType.row(line.label(), line.value())).toList());
	}

	private static Section purchase(Product product, boolean includePrice) {
		var rows = new ArrayList<Block>();
		rows.add(BlockType.row("제품", product.name()));
		if (includePrice && product.price() != null && !product.price().isBlank()) rows.add(BlockType.row("가격", product.price()));
		if (product.salesUrl() != null && !product.salesUrl().isBlank()) rows.add(BlockType.row("구매처", product.salesUrl()));
		return new Section(SectionKind.PURCHASE, SectionKind.PURCHASE.label(), null, rows);
	}
}
