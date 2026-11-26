package app.briefly.ad.domain.render;

/**
 * 나눈 칸의 사진 몫 범위 (카드 높이·너비의 비율, 0~1). {@link PhotoFit#room}이 고른다.
 *
 * @param least 적어도 이만큼 (0이면 글 양에 맞춘 칸 그대로)
 * @param most  많아야 이만큼 (1이면 제한 없음)
 */
public record PhotoRoom(double least, double most) {
	/** 제한 없음 */
	public static final PhotoRoom ANY = new PhotoRoom(0, 1);

	/** 글 양에 맞춘 칸에서 바꿀 것이 있는지 */
	public boolean limits() {
		return least > 0 || most < 1;
	}

	/** 최소만 뺀 범위 (사진 칸을 늘렸더니 글이 넘칠 때) */
	public PhotoRoom withoutLeast() {
		return new PhotoRoom(0, most);
	}
}
