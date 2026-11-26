package app.briefly.ad.domain.look;

import app.briefly.shared.domain.PhotoUse;
import app.briefly.shared.domain.TextLayout;

/**
 * 이번 광고의 꾸밈과 광고 옵션 (광고 제작에서 고른다). 비어 있는 항목은 알아서 정한다:
 * 색은 지난번에 쓴 색(없으면 기본 남색), 존댓말·이모지는 브랜드에 저장된 값(없으면 존댓말·이모지 없음),
 * 광고 옵션은 브랜드에 기억된 값(없으면 아래 기본값).
 *
 * @param color      카드 배경색 #RRGGBB. 글자가 안 보이면 렌더러가 자동으로 어둡게 한다
 * @param honorific  존댓말
 * @param emoji      캡션에 이모지 허용
 * @param photoUse   사진 쓰는 방식 (기본 AUTO: AI가 고름)
 * @param textLayout 사진 카드의 글 배치 (기본 AUTO)
 * @param showPrice  구매 안내 카드에 가격 표시 (기본 true)
 * @param creativeChoice 이번 광고의 예시·좋은 특징·배치 (선택하지 않으면 기존 방식)
 * @param cutout     제품 사진 배경을 지워 단색 배경 위에 (기본 false)
 */
public record Look(String color, Boolean honorific, Boolean emoji, PhotoUse photoUse, TextLayout textLayout,
		Boolean showPrice, Boolean cutout, CreativeChoice creativeChoice, AdExtras extras, CardStyle cardStyle) {

	public Look(String color, Boolean honorific, Boolean emoji, PhotoUse photoUse, TextLayout textLayout,
			Boolean showPrice, Boolean cutout, CreativeChoice creativeChoice, AdExtras extras) {
		this(color, honorific, emoji, photoUse, textLayout, showPrice, cutout, creativeChoice, extras, null);
	}

	public Look(String color, Boolean honorific, Boolean emoji, PhotoUse photoUse, TextLayout textLayout,
			Boolean showPrice, Boolean cutout, CreativeChoice creativeChoice) {
		this(color, honorific, emoji, photoUse, textLayout, showPrice, cutout, creativeChoice, null);
	}

	public Look(String color, Boolean honorific, Boolean emoji, PhotoUse photoUse, TextLayout textLayout,
			Boolean showPrice, Boolean cutout) {
		this(color, honorific, emoji, photoUse, textLayout, showPrice, cutout, null);
	}

	public static final Look NONE = new Look(null, null, null);

	public Look(String color, Boolean honorific, Boolean emoji) {
		this(color, honorific, emoji, null, null, null, null);
	}

	public boolean isEmpty() {
		return color == null && honorific == null && emoji == null && photoUse == null && textLayout == null
				&& showPrice == null && cutout == null && creativeChoice == null && extras == null && cardStyle == null;
	}

	/** 비어 있는 옵션을 다른 값(브랜드에 기억된 옵션)으로 채운다 */
	public Look orOptions(Look remembered) {
		if (remembered == null) return this;
		return new Look(color, honorific, emoji, photoUse != null ? photoUse : remembered.photoUse(),
				textLayout != null ? textLayout : remembered.textLayout(),
				showPrice != null ? showPrice : remembered.showPrice(), cutout != null ? cutout : remembered.cutout(), creativeChoice, extras, cardStyle != null ? cardStyle : remembered.cardStyle());
	}

	public Look withCardStyle(CardStyle style) {
		return new Look(color, honorific, emoji, photoUse, textLayout, showPrice, cutout, creativeChoice, extras, style);
	}

	public PhotoUse photoUseOrDefault() {
		return photoUse == null ? PhotoUse.AUTO : photoUse;
	}

	public TextLayout textLayoutOrDefault() {
		return creativeChoice != null ? TextLayout.SEPARATE : textLayout == null ? TextLayout.AUTO : textLayout;
	}

	public boolean showPriceOrDefault() {
		return showPrice == null || showPrice;
	}

	public boolean cutoutOrDefault() {
		return cutout != null && cutout;
	}
}
