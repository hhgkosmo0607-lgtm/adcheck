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
	 * @param facts 글에 쓰는 사실. 화장품의 전성분 구역은 "전성분"으로 시작하는 사실을 그대로 옮긴다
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
	private static final Pattern INGREDIENT_HEAD = Pattern.compile("^" + INGREDIENT_WORD + "\\s*[:：\\-]?\\s*");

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
			var sizes = new ArrayList<ProductSpecs.SpecLine>();
			var ingredients = new ArrayList<ProductSpecs.SpecLine>();
			var rest = new ArrayList<ProductSpecs.SpecLine>();
			for (var line : product.specs().lines()) {
				if (layout.allows(kind, SectionKind.SIZE) && sizeLine(line.label())) sizes.add(line);
				else if (layout.allows(kind, SectionKind.INGREDIENT_LIST) && line.label().contains(INGREDIENT_WORD)) ingredients.add(line);
				else rest.add(line);
			}
			if (!sizes.isEmpty()) sections.add(table(SectionKind.SIZE, sizes));
			if (layout.allows(kind, SectionKind.INGREDIENT_LIST)) ingredientList(product.facts(), ingredients).ifPresent(sections::add);
			if (!rest.isEmpty()) sections.add(table(SectionKind.SPECS, rest));
			sections.add(purchase(product, includePrice));
		}
		sections.sort(Comparator.comparingInt(section -> layout.rank(kind, section.kind())));
		int next = 0;
		for (int i = 0; i < sections.size() && next < photos.size(); i++) {
			if (sections.get(i).kind().takesPhoto()) sections.set(i, sections.get(i).withPhoto(photos.get(next++)));
		}
		return new PageDraft(written.title(), sections);
	}

	/** 사이즈 표로 옮길 줄인지. "모델명"·"모델 번호"는 치수가 아니라 상세 정보에 남긴다 */
	private static boolean sizeLine(String label) {
		String plain = label.replace(" ", "");
		if (plain.contains("모델명") || plain.contains("모델번호")) return false;
		return SIZE_WORDS.stream().anyMatch(plain::contains);
	}

	/**
	 * 전성분 구역:사실 목록에서 "전성분"으로 시작하는 첫 사실을 고치지 않고 옮긴다 (그 사실 번호를 단다).
	 * 그런 사실이 없으면 상세 정보의 "전성분" 줄을 쓴다. 둘 다 없으면 구역을 만들지 않는다.
	 */
	private static Optional<Section> ingredientList(List<Fact> facts, List<ProductSpecs.SpecLine> lines) {
		for (Fact fact : facts) {
			String content = fact.content().strip();
			if (!content.startsWith(INGREDIENT_WORD)) continue;
			String list = INGREDIENT_HEAD.matcher(content).replaceFirst("").strip();
			if (list.isEmpty()) continue;
			return Optional.of(new Section(SectionKind.INGREDIENT_LIST, SectionKind.INGREDIENT_LIST.label(), null,
					List.of(Block.text(list, List.of(fact.code())))));
		}
		if (lines.isEmpty()) return Optional.empty();
		return Optional.of(new Section(SectionKind.INGREDIENT_LIST, SectionKind.INGREDIENT_LIST.label(), null,
				lines.stream().map(line -> Block.text(line.value())).toList()));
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
