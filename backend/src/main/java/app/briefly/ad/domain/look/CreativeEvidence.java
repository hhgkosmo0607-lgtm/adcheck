package app.briefly.ad.domain.look;

import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** 이번 광고에만 쓰는 사용자 제공 자료. 출처의 진실성·권리를 외부에서 확인했다는 뜻은 아니다. */
public record CreativeEvidence(Comparison comparison, Review review, Offer offer) {
	public CreativeEvidence {
		int count = (comparison == null ? 0 : 1) + (review == null ? 0 : 1) + (offer == null ? 0 : 1);
		if (count != 1) throw new IllegalArgumentException("광고 자료는 비교·후기·혜택 중 하나만 보내주세요");
	}

	public sealed interface Material permits Comparison, Review, Offer {
		List<String> requiredText();
	}

	public Material material() {
		if (comparison != null) return comparison;
		return review != null ? review : offer;
	}

	public record Item(UUID productId, String factId) {
		public Item {
			if (productId == null) throw new IllegalArgumentException("비교할 제품을 골라주세요");
			factId = text(factId, 100, "비교할 특징 번호");
		}
	}
	public record Comparison(String criterion, String unit, LocalDate checkedOn, List<Item> items, boolean confirmed) implements Material {
		public Comparison {
			criterion = text(criterion, 80, "공통 비교 기준");
			unit = text(unit, 40, "공통 단위 또는 비교 방식");
			items = items == null ? List.of() : List.copyOf(items);
			if (checkedOn == null || items.size() < 2 || items.size() > 8 || !confirmed)
				throw new IllegalArgumentException("두 제품 이상의 특징·기준일과 같은 기준·단위로 비교 가능한지 확인해주세요");
		}
		public List<String> requiredText() { return List.of(criterion, unit, checkedOn.toString()); }
	}
	public record Review(UUID productId, String quote, String sourceUrl, boolean approved) implements Material {
		public Review {
			if (productId == null || !approved) throw new IllegalArgumentException("후기의 제품과 광고 사용 가능 여부를 확인해주세요");
			quote = text(quote, 300, "실제 후기 원문");
			sourceUrl = url(sourceUrl);
		}
		public List<String> requiredText() { return List.of(quote, sourceUrl); }
	}
	/** 원화 정수 금액만 받는다. 할인율은 만들지 않고 두 금액을 그대로 표시한다. 기간은 한국 날짜 양 끝 포함. */
	public record Offer(UUID productId, BigDecimal regularPrice, BigDecimal salePrice, LocalDate startsOn, LocalDate endsOn,
			String conditions, String sourceUrl, String salesUrl, boolean confirmed) implements Material {
		public Offer(UUID productId, Long regularPrice, Long salePrice, LocalDate startsOn, LocalDate endsOn,
				String conditions, String sourceUrl, String salesUrl, boolean confirmed) {
			this(productId, regularPrice == null ? null : BigDecimal.valueOf(regularPrice),
					salePrice == null ? null : BigDecimal.valueOf(salePrice), startsOn, endsOn, conditions, sourceUrl, salesUrl, confirmed);
		}
		public Offer {
			if (productId == null || regularPrice == null || salePrice == null || salePrice.signum() < 0 ||
					regularPrice.compareTo(salePrice) <= 0 || regularPrice.compareTo(BigDecimal.valueOf(1_000_000_000L)) > 0 ||
					regularPrice.stripTrailingZeros().scale() > 0 || salePrice.stripTrailingZeros().scale() > 0 || !confirmed)
				throw new IllegalArgumentException("정상가와 더 낮은 혜택가(원)를 적고 실제 판매 조건인지 확인해주세요");
			if (startsOn == null || endsOn == null || endsOn.isBefore(startsOn))
				throw new IllegalArgumentException("혜택 시작일과 종료일을 확인해주세요");
			regularPrice = regularPrice.setScale(0); salePrice = salePrice.setScale(0);
			conditions = text(conditions, 300, "혜택 조건 (없으면 조건 없음)");
			sourceUrl = url(sourceUrl); salesUrl = url(salesUrl);
		}
		public boolean endedBy(LocalDate today) {
			return endsOn.isBefore(today);
		}
		public List<String> requiredText() { return requiredText(false); }
		/** 새 카드 흐름만 원화 가격에 쉼표를 넣는다. 예전 캡션 표시는 유지한다. */
		public List<String> requiredText(boolean cardFlow) {
			return List.of("정상가 " + priceText(regularPrice, cardFlow) + "원", "혜택가 " + priceText(salePrice, cardFlow) + "원",
					startsOn + " ~ " + endsOn + " (한국 시간)", conditions, salesUrl);
		}
		private static String priceText(BigDecimal price, boolean cardFlow) {
			return cardFlow ? String.format(Locale.ROOT, "%,d", price.longValueExact()) : price.toPlainString();
		}
	}
	private static String text(String value, int max, String label) {
		if (value == null || value.isBlank() || value.length() > max)
			throw new IllegalArgumentException(label + "을(를) " + max + "자 이내로 적어주세요");
		return value.strip();
	}
	private static String url(String value) {
		value = text(value, 500, "출처·구매 링크");
		try {
			var uri = URI.create(value);
			if (!("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme())) ||
					uri.getHost() == null || uri.getUserInfo() != null) throw new IllegalArgumentException();
		} catch (IllegalArgumentException e) { throw new IllegalArgumentException("http 또는 https 출처·구매 링크를 적어주세요"); }
		return value;
	}
}
