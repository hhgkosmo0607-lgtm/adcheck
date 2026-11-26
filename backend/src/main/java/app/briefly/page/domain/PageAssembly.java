package app.briefly.page.domain;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import app.briefly.shared.domain.ProductSpecs;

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
	 */
	public record Product(String name, String price, String salesUrl, ProductSpecs specs) {
		public Product {
			specs = ProductSpecs.orNone(specs);
		}
	}

	/**
	 * @param photos 제품 사진 (대표 사진이 맨 앞). 대표 구역이 첫 사진을, 특징 구역이 남은 사진을 차례로 받는다
	 */
	public static PageDraft arrange(PageKind kind, PageDraft written, Product product, boolean includePrice, List<UUID> photos) {
		var sections = new ArrayList<Section>();
		for (Section section : written.sections()) {
			// AI가 써도 되는 구역만 남긴다. 상세 정보·구매 안내는 아래에서 코드가 만든다
			if (kind.allows(section.kind()) && !section.kind().filledByCode()) sections.add(section.withPhoto(null));
		}
		if (kind.rendered()) {
			if (product.specs().hasLines()) sections.add(specs(product.specs()));
			sections.add(purchase(product, includePrice));
		}
		sections.sort(Comparator.comparing(Section::kind));
		int next = 0;
		for (int i = 0; i < sections.size() && next < photos.size(); i++) {
			if (sections.get(i).kind().takesPhoto()) sections.set(i, sections.get(i).withPhoto(photos.get(next++)));
		}
		return new PageDraft(written.title(), sections);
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

	private static Section specs(ProductSpecs specs) {
		return new Section(SectionKind.SPECS, SectionKind.SPECS.label(), null,
				specs.lines().stream().map(line -> BlockType.row(line.label(), line.value())).toList());
	}

	private static Section purchase(Product product, boolean includePrice) {
		var rows = new ArrayList<Block>();
		rows.add(BlockType.row("제품", product.name()));
		if (includePrice && product.price() != null && !product.price().isBlank()) rows.add(BlockType.row("가격", product.price()));
		if (product.salesUrl() != null && !product.salesUrl().isBlank()) rows.add(BlockType.row("구매처", product.salesUrl()));
		return new Section(SectionKind.PURCHASE, SectionKind.PURCHASE.label(), null, rows);
	}
}
