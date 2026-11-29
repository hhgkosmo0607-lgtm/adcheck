package app.adcheck.catalog.domain;

import java.util.UUID;

/**
 * 사실 목록의 한 줄. AI는 브랜드 사실을 이 번호(code)로만 쓴다.
 *
 * @param evidence   근거. 없으면 이 사실을 핵심 메시지로 쓸 수 없다.
 * @param status     확정 / 확정 대기 / 이전 값. 글에는 확정만 들어간다
 * @param source     어디서 온 사실인지 (직접 입력·판매 페이지·사진·문서)
 * @param replacedBy 이 값을 대신한 새 사실의 ID. 이전 값일 때만 있다
 */
public record BrandFact(UUID id, String code, String content, String evidence, Status status, Source source, UUID replacedBy) {

	public enum Status {
		/** 확정: 글에 쓸 수 있다 */
		CONFIRMED,
		/** 확정 대기: 문서에서 뽑아 사람이 아직 확인하지 않았다 */
		PENDING,
		/** 이전 값: 새 값으로 바뀌었다. 글에 나오면 검수에서 걸린다 */
		RETIRED
	}

	public enum SourceKind {
		MANUAL, PAGE, PHOTO, DOCUMENT;

		/** 화면이 사실을 저장하면서 보낼 수 있는 출처인지. 문서 출처는 문서 작업만 만든다 */
		public boolean fromRequest() {
			return this != DOCUMENT;
		}
	}

	/**
	 * @param name    문서 이름 또는 판매 페이지 주소. 없을 수 있다
	 * @param locator "3쪽", "슬라이드 2" 같은 위치. 없을 수 있다
	 * @param quote   원문 인용. 없을 수 있다
	 */
	public record Source(SourceKind kind, String name, String locator, String quote) {

		public static final Source MANUAL = new Source(SourceKind.MANUAL, null, null, null);

		public Source {
			kind = kind == null ? SourceKind.MANUAL : kind;
			name = blankToNull(name);
			locator = blankToNull(locator);
			quote = blankToNull(quote);
		}

		public static Source document(String name, String locator, String quote) {
			return new Source(SourceKind.DOCUMENT, name, locator, quote);
		}

		/** 판매 페이지 후보인데 이름이 비어 있으면 판매 주소를 채운 사본 */
		public Source withPageAddress(String salesUrl) {
			return kind == SourceKind.PAGE && name == null ? new Source(kind, salesUrl, locator, quote) : this;
		}

		private static String blankToNull(String s) {
			return s == null || s.isBlank() ? null : s.strip();
		}
	}

	public BrandFact {
		status = status == null ? Status.CONFIRMED : status;
		source = source == null ? Source.MANUAL : source;
	}

	/** 직접 입력한 확정 사실 (예전부터 있던 모양) */
	public BrandFact(UUID id, String code, String content, String evidence) {
		this(id, code, content, evidence, Status.CONFIRMED, Source.MANUAL, null);
	}

	/** 아직 저장하지 않은 확정 사실. 번호는 저장소가 매긴다 */
	public static BrandFact confirmedDraft(String content, String evidence, Source source) {
		return new BrandFact(null, null, content, evidence, Status.CONFIRMED, source, null);
	}

	/** 아직 저장하지 않은 확정 대기 사실 (문서에서 뽑은 것) */
	public static BrandFact pendingDraft(String content, String evidence, Source source) {
		return new BrandFact(null, null, content, evidence, Status.PENDING, source, null);
	}

	/** 저장소가 번호를 매긴 사본 */
	public BrandFact saved(UUID id, String code) {
		return new BrandFact(id, code, content, evidence, status, source, replacedBy);
	}

	public boolean confirmed() {
		return status == Status.CONFIRMED;
	}

	public boolean pending() {
		return status == Status.PENDING;
	}

	public boolean retired() {
		return status == Status.RETIRED;
	}

	/** 확정한 사본 (대신한 사실 표시는 지운다) */
	public BrandFact confirm() {
		return new BrandFact(id, code, content, evidence, Status.CONFIRMED, source, null);
	}

	/** 이전 값으로 돌린 사본. 무엇이 대신했는지 남긴다 */
	public BrandFact retire(UUID replacedBy) {
		return new BrandFact(id, code, content, evidence, Status.RETIRED, source, replacedBy);
	}

	/** 확정 대기로 돌린 사본 (되돌리기에서 대신했던 사실) */
	public BrandFact backToPending() {
		return new BrandFact(id, code, content, evidence, Status.PENDING, source, null);
	}
}
