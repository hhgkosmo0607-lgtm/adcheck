package app.adcheck.catalog.application.port;

import java.net.URI;
import app.adcheck.shared.domain.ProductSpecs.SpecLine;
import java.util.List;
import java.util.Map;

/** 판매 페이지의 글과 사진을 읽는다. */
public interface SalesPageReader {
	/** specs: 표·정의 목록·콜론 쌍에서 읽은 상세 정보 줄 원문 전부 (고르기는 SpecCandidates) */
	public record Result(String text, String problem, List<SpecLine> specs) {
		public Result {
			specs = specs == null ? List.of() : List.copyOf(specs);
		}
        public Result(String text, String problem) { this(text, problem, List.of()); }
		public boolean ok() {
			return text != null;
		}

		public static Result fail(String problem) {
			return new Result(null, problem);
		}
	}

	record Fetched(URI finalUri, String contentType, byte[] body, Map<String, String> headers) {
        public Fetched(URI finalUri, String contentType, byte[] body) { this(finalUri, contentType, body, Map.of()); }
	}

	class FetchFailed extends Exception {
		public FetchFailed(String message) {
			super(message);
		}
	}

	Result read(String url);
	/** 후기 찾기용. 후기는 페이지가 뜬 뒤 따로 불러오는 쇼핑몰이 많아 처음 HTML이 길어도 브라우저로 읽는다. */
	Result readReviews(String url);
	List<String> imageUrls(String url) throws FetchFailed;
	Fetched image(String url) throws FetchFailed;
}
