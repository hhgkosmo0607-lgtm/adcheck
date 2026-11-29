package app.adcheck.ad.domain.render;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.SplittableRandom;
import java.util.function.IntPredicate;

import app.adcheck.ad.domain.CardCopy;
import app.adcheck.ad.domain.TemplateType;

/**
 * 카드마다 레이아웃 변형을 고른다. 칸(제목·본문)과 글자 수는 그대로이고 배치만 달라서 글자 수 규칙·넘침 검사가 그대로 유효하다.
 * 같은 시드면 항상 같은 결과이므로 같은 광고를 고치거나 되돌려도 모양이 바뀌지 않는다.
 * 앞 카드와 같은 변형이 연달아 나오지 않게 한다. 표지·구매 안내는 고정이다.
 */
public record LayoutChoice(long seed) {

	/**
	 * 사진이 들어가는 카드: 글은 표지처럼 사진 아래쪽에 ("top"). 위쪽에 쓰는 "bottom"은 옷의 깃·옷걸이 같은
	 * 제품 윗부분을 가려서 자동으로는 고르지 않는다.
	 */
	public static final List<String> WITH_PHOTO = List.of("top");
	/** 사진이 없는 카드 */
	public static final List<String> NO_PHOTO = List.of("left", "center", "quote");

	/** 룩북형은 사진이 주인공이라 색 상자(box·bubble) 없이 글자만 사진 위에. 같은 시드가 같은 모양이 되게 상자 자리는 글자 그림자로 둔다 */
	private static final List<String> FASHION_STYLES = List.of("quiet", "outline", "shadow", "shadow");
	private static final List<String> DEFAULT_STYLES = List.of("shadow", "box", "outline", "bubble", "quiet");

	/** 광고 하나의 사진 글 모양. 카드 배치와 별도로 골라 광고 전체에서 유지한다. 화면 캡처 틀은 글자 그림자 하나, 룩북형은 상자 없는 모양 */
	public String style(TemplateType template) {
		if (template.screenPhotos()) return "shadow";
		List<String> styles = template.captionsPhotos() ? FASHION_STYLES : DEFAULT_STYLES;
		return styles.get(new SplittableRandom(seed).nextInt(styles.size()));
	}

	/** @param hasPhoto 카드 번호(1부터) → 사진이 들어가는지 */
	public List<String> pick(List<CardCopy> cards, IntPredicate hasPhoto) {
		var rnd = new Random(seed);
		List<String> out = new ArrayList<>();
		String prev = null;
		for (CardCopy card : cards) {
			if (card.role().fixedLayout()) {
				out.add("fixed");
				prev = null;
				continue;
			}
			List<String> options = hasPhoto.test(card.index()) ? WITH_PHOTO : NO_PHOTO;
			String choice;
			do {
				choice = options.get(rnd.nextInt(options.size()));
			} while (choice.equals(prev) && options.size() > 1);
			out.add(choice);
			prev = choice;
		}
		return out;
	}
}
