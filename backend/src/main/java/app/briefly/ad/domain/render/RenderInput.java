package app.briefly.ad.domain.render;

import java.util.Map;
import java.util.Set;

import app.briefly.ad.domain.CopyResult;
import app.briefly.ad.domain.context.AdBrand;
import app.briefly.ad.domain.context.AdProduct;
import app.briefly.ad.domain.look.CreativeChoice;
import app.briefly.ad.domain.look.AdExtras;
import app.briefly.ad.domain.look.CardStyle;
import app.briefly.shared.domain.PhotoFocus;
import app.briefly.shared.domain.ProductSpecs;

/**
 * 렌더러 입력.
 *
 * @param cardPhotos 카드 번호(1부터) → 넣을 사진. 없는 카드는 사진 없는 레이아웃. 어떤 사진을 넣을지는 PhotoPlanner가 정한다.
 * @param screens    사진이 앱·서비스 화면 캡처인지. 캡처는 카드에 꽉 채우지 않고 기기 틀 안에 통째로 보이고, 글은 그 아래 칸에 쓴다
 *                   (캡처 속 글자 위에 광고 글이 겹치지 않게)
 * @param options    사용자가 고른 광고 옵션 (글 배치, 가격 표시, 누끼 사진). 고르지 않았으면 {@link Options#DEFAULT}
 */
public record RenderInput(CopyResult copy, AdBrand brand, AdProduct product, Map<Integer, Image> cardPhotos, Image logo,
		long layoutSeed, boolean screens, Options options) {

	public RenderInput {
		cardPhotos = cardPhotos == null ? Map.of() : Map.copyOf(cardPhotos);
		options = options == null ? Options.DEFAULT : options;
	}

	public RenderInput(CopyResult copy, AdBrand brand, AdProduct product, Map<Integer, Image> cardPhotos, Image logo,
			long layoutSeed, boolean screens) {
		this(copy, brand, product, cardPhotos, logo, layoutSeed, screens, Options.DEFAULT);
	}

	/**
	 * 광고 옵션 중 그리기에 쓰는 것.
	 *
	 * @param textLayout  글 배치: AUTO(알아서) / OVERLAY(사진 위에 글) / SEPARATE(사진과 글 칸을 나눔, 사진 위에 글을 올리지 않음)
	 * @param showPrice   구매 안내 카드에 가격을 보일지
	 * @param cutoutCards 배경을 지운 제품 사진(투명 PNG)이 들어간 카드 번호. 단색 배경 위에 통째로 올린다
	 * @param specs       혼합형 상세 카드에 그대로 그릴 제품 상세 정보 (브리프에 저장한 사본)
	 */
	public record Options(TextLayout textLayout, boolean showPrice, Set<Integer> cutoutCards,
			CreativeChoice creativeChoice, AdExtras extras, ProductSpecs specs, CardStyle cardStyle) {
		public Options(TextLayout textLayout, boolean showPrice, Set<Integer> cutoutCards,
				CreativeChoice creativeChoice, AdExtras extras, ProductSpecs specs) {
			this(textLayout, showPrice, cutoutCards, creativeChoice, extras, specs, null);
		}
		public Options(TextLayout textLayout, boolean showPrice, Set<Integer> cutoutCards,
				CreativeChoice creativeChoice, AdExtras extras) {
			this(textLayout, showPrice, cutoutCards, creativeChoice, extras, null);
		}
		public Options(TextLayout textLayout, boolean showPrice, Set<Integer> cutoutCards, CreativeChoice creativeChoice) {
			this(textLayout, showPrice, cutoutCards, creativeChoice, null);
		}
		public Options(TextLayout textLayout, boolean showPrice, Set<Integer> cutoutCards) {
			this(textLayout, showPrice, cutoutCards, null);
		}

		public static final Options DEFAULT = new Options(TextLayout.AUTO, true, Set.of());

		public Options {
			textLayout = textLayout == null ? TextLayout.AUTO : textLayout;
			cutoutCards = cutoutCards == null ? Set.of() : Set.copyOf(cutoutCards);
			specs = ProductSpecs.orNone(specs);
		}

		public String styleClass() { return cardStyle == null ? "" : cardStyle.cssClass(); }
		public String typography() { return cardStyle == null ? "" : cardStyle.typography(); }

		public boolean cutout(int card) {
			return cutoutCards.contains(card);
		}
	}

	public enum TextLayout {
		AUTO, OVERLAY, SEPARATE;

		/** 화면·규격 값(문자열)에서. 모르는 값이나 null은 AUTO */
		public static TextLayout of(String value) {
			if (value == null) return AUTO;
			try {
				return valueOf(value.strip().toUpperCase());
			} catch (IllegalArgumentException e) {
				return AUTO;
			}
		}
	}

	public RenderInput(CopyResult copy, AdBrand brand, AdProduct product, Map<Integer, Image> cardPhotos, Image logo) {
		this(copy, brand, product, cardPhotos, logo, 0L);
	}

	public RenderInput(CopyResult copy, AdBrand brand, AdProduct product, Map<Integer, Image> cardPhotos, Image logo,
			long layoutSeed) {
		this(copy, brand, product, cardPhotos, logo, layoutSeed, false);
	}

	/** @param focus 제품(주 피사체) 위치. 모르면 null이고, 그러면 칸 가운데(꽉 채운 카드는 위쪽)로 자른다 */
	public record Image(byte[] bytes, String contentType, PhotoFocus focus) {
		public Image {
			bytes = bytes == null ? null : bytes.clone();
		}

		@Override
		public byte[] bytes() {
			return bytes == null ? null : bytes.clone();
		}

		public Image(byte[] bytes, String contentType) {
			this(bytes, contentType, null);
		}
	}
}
