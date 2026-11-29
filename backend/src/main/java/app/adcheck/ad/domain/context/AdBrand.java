package app.adcheck.ad.domain.context;

import java.util.List;
import java.util.UUID;

import app.adcheck.ad.domain.look.Look;
import app.adcheck.ad.domain.look.CardStyle;
import app.adcheck.shared.domain.PhotoUse;
import app.adcheck.shared.domain.TextLayout;

/**
 * 브랜드 정보 (설계서 6장). 거의 안 바뀌는 것만 둔다: 말투·타깃·금지 표현·품목 분류·디자인.
 * 제품 이름·가격·판매 링크·장점·사진은 제품(AdProduct)에 있다.
 */
public record AdBrand(
		UUID id,
		String name,
		String target,
		Tone tone,
		Category category,
		List<String> forbiddenTerms,
		Design design) {
	public AdBrand {
		forbiddenTerms = forbiddenTerms == null ? null : List.copyOf(forbiddenTerms);
	}

	/** @param personality 친근함, 차분함, 고급스러움 같은 브랜드 성격 */
	public record Tone(boolean honorific, boolean emoji, String personality) {
	}

	/**
	 * @param font 서비스가 제공하는 상업용 무료 글꼴 중 하나
	 * @param photoUse·textLayout·showPrice·cutout 마지막으로 고른 광고 옵션 (다음 광고의 기본값, 없으면 null)
	 */
	public record Design(String primaryColor, String font, UUID logoAssetId, PhotoUse photoUse, TextLayout textLayout,
			Boolean showPrice, Boolean cutout, String cardStyle) {

		public Design(String primaryColor, String font, UUID logoAssetId, PhotoUse photoUse, TextLayout textLayout,
				Boolean showPrice, Boolean cutout) {
			this(primaryColor, font, logoAssetId, photoUse, textLayout, showPrice, cutout, null);
		}

		public Design(String primaryColor, String font, UUID logoAssetId) {
			this(primaryColor, font, logoAssetId, null, null, null, null);
		}

		/** 기억된 광고 옵션 (색·말투는 빼고) */
		public Look options() {
			return new Look(null, null, null, photoUse, textLayout, showPrice, cutout)
					.withCardStyle(cardStyle == null ? null : CardStyle.valueOf(cardStyle));
		}

		Design withColor(String color) {
			return new Design(color, font, logoAssetId, photoUse, textLayout, showPrice, cutout, cardStyle);
		}
	}

	/**
	 * 이번 광고에서 고른 색으로 바꾼 사본 (저장하지 않는다). color가 비면 색을 고르지 않은 것이므로 색을 비워서
	 * 렌더러가 사진에서 어울리는 색을 고르게 한다.
	 */
	public AdBrand withColor(String color) {
		if (color == null || color.isBlank()) {
			if (design == null || design.primaryColor() == null) return this;
			return new AdBrand(id, name, target, tone, category, forbiddenTerms, design.withColor(null));
		}
		var d = design == null ? new Design(color, null, null) : design.withColor(color);
		return new AdBrand(id, name, target, tone, category, forbiddenTerms, d);
	}

	/** 품목 분류. 법규 검수 기준을 정한다. MVP는 일반 품목만 받는다. */
	public enum Category {
		GENERAL("일반"),
		COSMETICS("화장품"),
		HEALTH_FOOD("건강기능식품"),
		FOOD("식품"),
		MEDICAL_DEVICE("의료기기");

		private final String label;

		Category(String label) {
			this.label = label;
		}

		public String label() {
			return label;
		}
	}
}
