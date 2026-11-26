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
