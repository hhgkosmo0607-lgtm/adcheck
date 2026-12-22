package app.adcheck.catalog.application.api;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import app.adcheck.shared.domain.ProductLine;
import app.adcheck.shared.domain.ProductSpecs;

/**
 * 결과물(블로그 글·상세페이지)을 만들 때 읽는 제품 재료: 브랜드 + 제품 + 확정 사실 + 사진.
 * 사실은 확정된 것만, 사진은 로고를 뺀 제품 사진을 사용자가 정한 순서대로 담는다.
 */
public record ProductSheet(Brand brand, Product product, List<Fact> facts, List<Photo> photos) {

	public ProductSheet {
		facts = facts == null ? List.of() : List.copyOf(facts);
		photos = photos == null ? List.of() : List.copyOf(photos);
	}

	/**
	 * @param forbiddenTerms 브랜드에서 쓰지 않기로 한 표현. 없으면 null
	 * @param color          브랜드 대표 색. 없으면 null
	 */
	public record Brand(UUID id, String name, Tone tone, List<String> forbiddenTerms, String color) {
		public Brand {
			forbiddenTerms = forbiddenTerms == null ? null : List.copyOf(forbiddenTerms);
		}
	}

	/** @param personality 친근함, 차분함 같은 브랜드 성격 */
	public record Tone(boolean honorific, boolean emoji, String personality) {
	}

	/**
	 * @param displayPrice 숫자 가격을 원화 표시로 바꾼 것 (예: "39,000원"). 숫자가 아니면 적힌 그대로
	 * @param target       글의 타깃: 제품 타깃, 없으면 브랜드 타깃
	 * @param line         업종 (상세페이지 구성을 처음 고를 때). 제품의 마지막 광고 장르로 정한다
	 */
	public record Product(UUID id, UUID brandId, String name, String price, String displayPrice, String salesUrl,
			String target, ProductSpecs specs, ProductLine line) {
		public Product {
			specs = ProductSpecs.orNone(specs);
		}
	}

	/** 확정 사실 한 줄. 글은 이 번호(code)로만 사실을 단다 */
	public record Fact(UUID id, String code, String content, String evidence) {
		public boolean hasEvidence() {
			return evidence != null && !evidence.isBlank();
		}
	}

	public record Photo(UUID id, String storagePath, String contentType, boolean needsAnalysis) {
		public Photo(UUID id, String storagePath, String contentType) {
			this(id, storagePath, contentType, false);
		}
	}

	/**
	 * 새 값으로 바뀌어 더는 쓰지 않는 사실(이전 값).
	 *
	 * @param current 대신 쓰는 지금 사실. 지워졌으면 null
	 */
	public record RetiredFact(Fact old, Fact current) {
	}

	public Optional<Fact> fact(String code) {
		return facts.stream().filter(f -> f.code().equals(code)).findFirst();
	}

	/** 고른 사실만 남긴 사본. 비었으면 그대로 */
	public ProductSheet onlyFacts(Collection<String> codes) {
		if (codes == null || codes.isEmpty()) return this;
		var keep = Set.copyOf(codes);
		return new ProductSheet(brand, product, facts.stream().filter(f -> keep.contains(f.code())).toList(), photos);
	}
}
