package app.adcheck.ad.domain.context;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.Set;
import java.util.Optional;

/**
 * 엔진이 보는 정보 묶음: 브랜드(말투·디자인) + 광고할 제품(이름·가격·링크) + 그 제품의 장점과 사진.
 * assets에는 제품 사진과 브랜드 로고가 함께 들어 있다.
 */
public record AdContext(AdBrand brand, AdProduct product, List<AdFact> facts, List<AdPhoto> assets, List<AdProduct> products, List<AdMaterial> materials) {

	public AdContext(AdBrand brand, AdProduct product, List<AdFact> facts, List<AdPhoto> assets, List<AdProduct> products) {
		this(brand, product, facts, assets, products, List.of());
	}

	/** 그 사진들을 뺀 재료 (예: 아직 분석 전인 사진) */
	public AdContext withoutAssets(Set<UUID> ids) {
		if (ids.isEmpty()) return this;
		return new AdContext(brand, product, facts, assets.stream().filter(a -> !ids.contains(a.id())).toList(), products, materials);
	}

	public AdContext withMaterials(List<AdMaterial> materials) {
		return new AdContext(brand, product, facts, assets, products, materials);
	}

	public AdContext(AdBrand brand, AdProduct product, List<AdFact> facts, List<AdPhoto> assets) {
		this(brand, product, facts, assets, product == null ? List.of() : List.of(product));
	}

	public AdContext {
		products = products == null ? List.of() : List.copyOf(products);
		facts = facts == null ? List.of() : List.copyOf(facts);
		assets = assets == null ? List.of() : List.copyOf(assets);
		materials = AdMaterial.select(materials, facts);
	}

	/**
	 * 셀러가 고른 사실만 남긴 사본 (만들기 화면의 "넣을 사실").
	 *
	 * @param codes 고른 사실 번호. 비었으면 확정 사실을 모두 쓴다 (예전 요청과 고르지 않은 경우)
	 */
	public AdContext onlyFacts(Collection<String> codes) {
		if (codes == null || codes.isEmpty()) return this;
		var keep = Set.copyOf(codes);
		return new AdContext(brand, product, facts.stream().filter(f -> keep.contains(f.code())).toList(), assets, products, materials);
	}

	/** 이 광고의 기본 타깃: 제품 타깃, 없으면 브랜드 타깃 */
	public String target() {
		if (product != null && product.target() != null && !product.target().isBlank()) return product.target();
		return brand.target();
	}

	/** 저장 전 요청 타깃을 반영한 사본. 제품 목록도 같은 값으로 맞춘다. */
	public AdContext withProductTarget(String target) {
		if (product == null || target == null) return this;
		return new AdContext(brand, product.withTarget(target), facts, assets,
				products.stream().map(p -> p.id().equals(product.id()) ? p.withTarget(target) : p).toList(), materials);
	}

	/** 로고를 뺀 광고 사진을 사용자가 정한 순서대로. 맨 앞 사진이 대표(표지)다 */
	public List<AdPhoto> photos() { return assets.stream().filter(p -> p.kind() != AdPhoto.Kind.LOGO).toList(); }

	/** 로고를 뺀 광고 사진 수. */
	public int photoCount() { return photos().size(); }

	public int sceneCount() { return (int) assets.stream().filter(p -> p.kind() == AdPhoto.Kind.SCENE).count(); }

	public Optional<AdFact> fact(String code) {
		return facts.stream().filter(f -> f.code().equals(code)).findFirst();
	}
}
