package app.briefly.page.domain;

import java.util.Locale;

/** 블록 모양. SPEC_ROW의 글은 "이름|값"이다. */
public enum BlockType {
	TEXT, BULLET, SPEC_ROW, NOTICE;

	public boolean bullet() {
		return this == BULLET;
	}

	public boolean specRow() {
		return this == SPEC_ROW;
	}

	public boolean notice() {
		return this == NOTICE;
	}

	/**
	 * AI가 쓴 이름을 읽는다. 모르는 이름과 코드만 만드는 표 줄·안내(필수 고지)는 보통 문단으로 본다.
	 * AI가 쓴 안내를 고지로 두면 화면에서 고칠 수 없고 브랜드 고지로 오해된다.
	 */
	public static BlockType read(String name) {
		try {
			BlockType type = valueOf(String.valueOf(name).strip().toUpperCase(Locale.ROOT));
			return type == SPEC_ROW || type == NOTICE ? TEXT : type;
		} catch (IllegalArgumentException e) {
			return TEXT;
		}
	}

	public Block of(String text) {
		return new Block(this, text, null);
	}

	/** 코드가 붙이는 안내(필수 고지) 블록 */
	public static Block noticeOf(String text) {
		return new Block(NOTICE, text, null);
	}

	/** 표 한 줄 ("이름|값") */
	public static Block row(String label, String value) {
		return new Block(SPEC_ROW, label + "|" + value, null);
	}
}
