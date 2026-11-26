package app.briefly.ad.domain;

import java.util.List;
import java.util.Objects;

/**
 * 자동 검사를 끝까지 통과하지 못한 곳을 코드가 정리한 안내 한 줄. 결과 화면에 그대로 보여 준다.
 *
 * @param card 카드 번호 (1부터). 캡션·해시태그·카드 전체면 0
 * @param slot 칸 이름, caption, hashtags 또는 null
 * @param text 정리한 뒤의 글. 사용자가 이 칸을 고치면 안내를 거둔다. 뺀 카드는 null
 */
public record CopyNotice(Kind kind, int card, String slot, String text, String message) {

	public enum Kind {
		/** 코드가 줄이거나 채우거나 바꿈 */
		FIXED,
		/** 카드를 빼고 장수를 줄임 */
		DROPPED,
		/** 법규 검수에 걸린 표현을 빼거나 바꿈. 게시 전에 확인해야 한다 */
		CHECK,
		/** 문장을 다듬으면 좋은 곳. 게시를 막지 않는다 */
		STYLE;

		/** 사용자가 확인하기 전에는 자동으로 게시하지 않는다. */
		public boolean blocksAutoPublish() { return this == CHECK; }
	}

	/** 지금 문안에도 그대로 남아 있는 안내만. 사용자가 고친 칸의 안내는 거둔다. */
	public static List<CopyNotice> carried(List<CopyNotice> notices, CopyResult copy) {
		return notices == null ? List.of() : notices.stream().filter(n -> n.stillApplies(copy)).toList();
	}

	boolean stillApplies(CopyResult copy) {
		if (kind == Kind.DROPPED || text == null) return true;
		if (card == 0) return Objects.equals("caption".equals(slot) ? copy.caption() : String.join(" ", copy.hashtags()), text);
		return card <= copy.cards().size() && Objects.equals(copy.cards().get(card - 1).text(slot), text);
	}
}
