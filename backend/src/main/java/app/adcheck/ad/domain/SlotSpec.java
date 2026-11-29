package app.adcheck.ad.domain;

/**
 * 카드 안의 칸 하나의 규격. 엔진(프롬프트·자동 검사)과 렌더러가 같은 값을 쓴다.
 *
 * @param maxLength 공백 포함 최대 글자 수. 넘으면 실패.
 * @param claim     true면 장점 문장이라 사실 번호(또는 정보형의 일반 지식 표시)가 반드시 있어야 한다.
 */
public record SlotSpec(String name, int maxLength, boolean required, boolean claim) {

	public static SlotSpec title(int max) {
		return new SlotSpec("title", max, true, false);
	}

	public static SlotSpec subtitle(int max) {
		return new SlotSpec("subtitle", max, false, false);
	}

	public static SlotSpec body(int max) {
		return new SlotSpec("body", max, true, false);
	}

	public static SlotSpec claimBody(int max) {
		return new SlotSpec("body", max, true, true);
	}
}
