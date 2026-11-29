package app.adcheck.catalog.application;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import app.adcheck.catalog.application.port.BrandStore;
import app.adcheck.catalog.application.port.ProductStore;
import app.adcheck.catalog.domain.Asset;
import app.adcheck.catalog.domain.Brand;
import app.adcheck.catalog.domain.BrandFact;
import app.adcheck.catalog.domain.Product;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.error.BadRequestException;
import app.adcheck.shared.domain.error.NotFoundException;

public class BrandService {

	public record Materials(Brand brand, Product product, List<BrandFact> facts, List<Asset> assets, List<Product> products) {
		Materials(Brand brand, Product product, List<BrandFact> facts, List<Asset> assets) {
			this(brand, product, facts, assets, product == null ? List.of() : List.of(product));
		}
	}

	private final BrandStore brands;
	private final ProductStore products;

	public BrandService(BrandStore brands, ProductStore products) {
		this.brands = brands;
		this.products = products;
	}

	/** 제품 광고 하나에 필요한 정보: 제품의 브랜드, 제품의 장점, 제품 사진 + 브랜드 로고. */
	public Materials context(UserId user, UUID productId) {
		Product product = products.find(user, productId).orElseThrow(() -> new NotFoundException("제품"));
		Brand brand = brands.find(user, product.brandId()).orElseThrow(() -> new NotFoundException("브랜드"));
		var assets = new ArrayList<>(brands.productPhotos(user, productId));
		UUID logo = brand.design() == null ? null : brand.design().logoAssetId();
		if (logo != null) brands.asset(user, logo).ifPresent(assets::add);
		return new Materials(brand, product, confirmedFacts(user, productId), assets);
	}

	/** 제품별 원래 사실·사진과 브랜드 사진을 읽는다. */
	public record ProductMaterials(Product product, List<BrandFact> facts, List<Asset> assets) {}
	public record SubjectMaterials(Brand brand, List<ProductMaterials> products, List<Asset> assets) {}

	public SubjectMaterials materials(UserId user, UUID brandId, List<UUID> productIds, List<UUID> photoIds) {
		Brand brand = brands.find(user, brandId).orElseThrow(() -> new NotFoundException("브랜드"));
		var selected = new ArrayList<ProductMaterials>();
		for (UUID id : productIds) {
			Product p = products.find(user, id).orElseThrow(() -> new NotFoundException("제품"));
			if (!brandId.equals(p.brandId())) throw new BadRequestException("같은 브랜드의 제품을 골라주세요");
			selected.add(new ProductMaterials(p, confirmedFacts(user, p.id()), brands.productPhotos(user, p.id())));
		}
		var assets = new ArrayList<Asset>();
		for (UUID id : photoIds) {
			Asset a = brands.asset(user, id).filter(x -> brandId.equals(x.brandId()) && x.productId() == null && x.kind() != Asset.Kind.LOGO)
					.orElseThrow(() -> new NotFoundException("주제 사진"));
			assets.add(a);
		}
		UUID logo = brand.design() == null ? null : brand.design().logoAssetId();
		if (logo != null) brands.asset(user, logo).ifPresent(assets::add);
		return new SubjectMaterials(brand, List.copyOf(selected), List.copyOf(assets));
	}

	/** 글에는 확정된 사실만 들어간다. 확정 대기와 이전 값은 광고·블로그·상세 재료에서 뺀다 */
	private List<BrandFact> confirmedFacts(UserId user, UUID productId) {
		return products.facts(user, productId).stream().filter(BrandFact::confirmed).toList();
	}
}
