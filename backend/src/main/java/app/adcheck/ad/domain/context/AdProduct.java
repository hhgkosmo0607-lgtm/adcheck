package app.adcheck.ad.domain.context;

import java.util.UUID;

import app.adcheck.shared.domain.ProductSpecs;

/**
 * 광고할 제품. 사진·장점(사실 목록)·상세 정보가 여기에 묶여 다음 광고에서 다시 쓰인다.
 *
 * @param target 이 제품의 타깃. null이면 브랜드 타깃을 쓴다
 * @param specs  상세 정보. 혼합형 상세 카드가 입력 그대로 표로 그린다. 없으면 빈 목록
 */
public record AdProduct(UUID id, UUID brandId, String name, String price, String salesUrl, String target, String genre,
		ProductSpecs specs) {

	public AdProduct {
		specs = ProductSpecs.orNone(specs);
	}

	public AdProduct(UUID id, UUID brandId, String name, String price, String salesUrl, String target, String genre) {
		this(id, brandId, name, price, salesUrl, target, genre, null);
	}

	public AdProduct(UUID id, UUID brandId, String name, String price, String salesUrl, String target) {
		this(id, brandId, name, price, salesUrl, target, null, null);
	}

	public AdProduct(UUID id, UUID brandId, String name, String price, String salesUrl) {
		this(id, brandId, name, price, salesUrl, null, null, null);
	}

	/** 저장한 가격은 그대로 두고 숫자 가격만 원화 표시로 바꾼다. */
	public String displayPrice() {
		if (price == null || !price.matches("[0-9,\\s]+")) return price;
		String digits = price.replaceAll("[,\\s]", "");
		if (digits.isEmpty()) return price;
		return new java.math.BigInteger(digits).toString().replaceAll("(\\d)(?=(\\d{3})+$)", "$1,") + "원";
	}

	public AdProduct withTarget(String target) {
		return new AdProduct(id, brandId, name, price, salesUrl, target, genre, specs);
	}

	public AdProduct withPrice(String price) {
		return new AdProduct(id, brandId, name, price, salesUrl, target, genre, specs);
	}

	public AdProduct withSalesUrl(String salesUrl) {
		return new AdProduct(id, brandId, name, price, salesUrl, target, genre, specs);
	}

	/** 상세 정보만 바꾼 사본. */
	public AdProduct withSpecs(ProductSpecs specs) {
		return new AdProduct(id, brandId, name, price, salesUrl, target, genre, specs);
	}
}
