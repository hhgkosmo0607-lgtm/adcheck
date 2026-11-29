package app.adcheck.ad.adapter.out.render;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import app.adcheck.ad.domain.CardRole;
import app.adcheck.ad.domain.CardCopy;
import app.adcheck.ad.domain.context.AdBrand;
import app.adcheck.ad.domain.context.AdProduct;

/** 카드 역할에 맞는 채울 자리와 값을 만든다. */
final class CardFills {
	/** AI 디자인에서 쓸 수 있는 채울 자리와 그 값 (값이 없는 자리는 빠진다). 디자인을 짤 때 자리 이름 목록으로도 쓴다 */
	static Map<String, Object> fills(AdBrand brand, AdProduct product, int index,
			int total, int ordinal, CardRole role, boolean showPrice) {
		Map<String, Object> f = new LinkedHashMap<>();
		if (brand.name() != null && !brand.name().isBlank()) f.put("brand", brand.name());
		if (role.numbered()) f.put("num", "%02d".formatted(ordinal));
		if (role.carriesProduct() && product != null) {
			if (product.name() != null) f.put("product", product.name());
			if (showPrice && product.displayPrice() != null && !product.displayPrice().isBlank()) f.put("price", product.displayPrice());
			if (product.salesUrl() != null) f.put("link", "프로필 링크에서 확인하세요");
		}
		return f;
	}

	/** 실제 문안에 이미 있는 구매 안내 줄은 빈 자리로 둔다. 제품·가격 필수 검사에는 영향이 없다. */
	static Map<String, Object> fills(AdBrand brand, AdProduct product, CardCopy card,
			int total, int ordinal, boolean showPrice) {
		var values = fills(brand, product, card.index(), total, ordinal, card.role(), showPrice);
		if (!card.needsProfileLink()) values.remove("link");
		return values;
	}

	/** 이 카드에서 쓸 수 있는 자리 이름 (값이 없는 자리는 비어 있을 뿐 잘못이 아니다: 판매 링크가 없는 제품의 link 등). 가격을 빼면 price는 쓸 수 없다 */
	static List<String> allowedFills(CardRole role, boolean showPrice) {
		if (role.carriesProduct()) {
			return showPrice ? List.of("brand", "product", "price", "link") : List.of("brand", "product", "link");
		}
		return role.numbered() ? List.of("brand", "num") : List.of("brand");
	}
}
