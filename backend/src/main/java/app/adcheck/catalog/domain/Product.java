package app.adcheck.catalog.domain;

import java.util.UUID;

import app.adcheck.shared.domain.ProductSpecs;

/**
 * 광고할 제품. 사진·장점(사실 목록)·상세 정보가 여기에 묶여 다음 광고에서 다시 쓰인다.
 *
 * @param target 이 제품의 타깃. null이면 브랜드 타깃을 쓴다
 * @param specs  상세 정보 (용량·무게·소재 같은 항목·내용 줄). 없으면 빈 목록
 */
public record Product(UUID id, UUID brandId, String name, String price, String salesUrl, String target, String genre,
		ProductSpecs specs) {

	public Product {
		specs = ProductSpecs.orNone(specs);
	}

	public Product(UUID id, UUID brandId, String name, String price, String salesUrl, String target, String genre) {
		this(id, brandId, name, price, salesUrl, target, genre, null);
	}

	public Product(UUID id, UUID brandId, String name, String price, String salesUrl, String target) {
		this(id, brandId, name, price, salesUrl, target, null, null);
	}

	public Product(UUID id, UUID brandId, String name, String price, String salesUrl) {
		this(id, brandId, name, price, salesUrl, null, null, null);
	}
}
