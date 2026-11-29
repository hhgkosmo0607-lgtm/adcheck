package app.adcheck.shared.domain;

/** 저장소 안 사진 파일 이름 규칙. 원본 옆에 붙는 파생 파일 이름을 한 곳에서 정한다. */
public final class PhotoPaths {
	private PhotoPaths() {
	}

	/** 누끼(배경 지운) 사진: 원본 경로 뒤에 붙는다 */
	public static String cutout(String original) {
		return original + ".cutout.png";
	}
}
