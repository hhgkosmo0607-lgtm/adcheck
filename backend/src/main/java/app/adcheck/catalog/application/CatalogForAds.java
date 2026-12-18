package app.adcheck.catalog.application;

import java.util.List;
import java.util.stream.Collectors;
import java.util.Set;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import app.adcheck.ad.application.port.CatalogReader;
import app.adcheck.ad.application.port.CatalogWriter;
import app.adcheck.ad.domain.context.AdMaterials;
import app.adcheck.ad.domain.context.AdMaterial;
import app.adcheck.ad.domain.look.Look;
import app.adcheck.ad.domain.context.AdBrand;
import app.adcheck.ad.domain.context.AdContext;
import app.adcheck.ad.domain.context.AdFact;
import app.adcheck.ad.domain.context.AdPhoto;
import app.adcheck.ad.domain.context.AdProduct;
import app.adcheck.ad.domain.context.RetiredFact;
import app.adcheck.catalog.application.port.BrandStore;
import app.adcheck.catalog.application.port.ProductStore;
import app.adcheck.catalog.domain.Asset;
import app.adcheck.catalog.domain.Brand;
import app.adcheck.catalog.domain.BrandFact;
import app.adcheck.catalog.domain.Product;
import app.adcheck.shared.domain.UserId;

/** 광고의 조회·저장 포트를 기존 브랜드·제품 서비스와 저장소에 연결한다. */
public class CatalogForAds implements CatalogReader, CatalogWriter {

	private final BrandService brandService;
    private final AdMaterialFinder materialFinder;
	private final ProductStore products;
	private final BrandStore brands;
	private final PhotoAnalysis analysis;

	public CatalogForAds(BrandService brandService, ProductStore products, BrandStore brands, AdMaterialFinder materialFinder, PhotoAnalysis analysis) {
		this.brandService = brandService;
        this.materialFinder = materialFinder;
		this.products = products;
		this.brands = brands;
		this.analysis = analysis;
	}

    @Override
    public List<AdMaterial> advertisingMaterials(UserId user, UUID requestId, AdContext context) {
        return materialFinder.find(user, requestId, context);
    }

	@Override
	public void finishPhotoAnalysis(UserId user, List<UUID> productIds) {
		productIds.stream().filter(Objects::nonNull).distinct().forEach(id -> analysis.finishPending(user, id));
	}

	@Override
	public Set<UUID> unanalyzedPhotos(UserId user, List<UUID> productIds) {
		return productIds.stream().filter(Objects::nonNull).distinct().flatMap(id -> brands.productPhotos(user, id).stream())
				.filter(Asset::needsAnalysis).map(Asset::id).collect(Collectors.toSet());
	}

	@Override
	public AdContext context(UserId user, UUID productId) {
		return context(brandService.context(user, productId));
	}

	@Override
	public AdMaterials materials(UserId user, UUID brandId, List<UUID> productIds, List<UUID> photoIds) {
		var m = brandService.materials(user, brandId, productIds, photoIds);
		return new AdMaterials(brand(m.brand()), m.products().stream().map(p -> new AdMaterials.ProductMaterials(
				product(p.product()), p.facts().stream().map(CatalogForAds::fact).toList(),
				p.assets().stream().map(CatalogForAds::photo).toList())).toList(),
				m.assets().stream().map(CatalogForAds::photo).toList());
	}

	@Override
	public Optional<AdProduct> findProduct(UserId user, UUID productId) {
		return products.find(user, productId).map(CatalogForAds::product);
	}

	@Override
	public Optional<AdBrand> findBrand(UserId user, UUID brandId) {
		return brands.find(user, brandId).map(CatalogForAds::brand);
	}

	@Override
	public List<AdFact> facts(UserId user, UUID productId) {
		return products.facts(user, productId).stream().filter(BrandFact::confirmed).map(CatalogForAds::fact).toList();
	}

	@Override
	public List<RetiredFact> retiredFacts(UserId user, UUID productId) {
		var all = products.facts(user, productId);
		return all.stream().filter(BrandFact::retired).map(old -> new RetiredFact(fact(old),
				all.stream().filter(f -> f.confirmed() && f.id().equals(old.replacedBy())).findFirst().map(CatalogForAds::fact).orElse(null)))
				.toList();
	}

	private static AdContext context(BrandService.Materials m) {
		return new AdContext(brand(m.brand()), product(m.product()), m.facts().stream().map(CatalogForAds::fact).toList(),
				m.assets().stream().map(CatalogForAds::photo).toList(), m.products().stream().map(CatalogForAds::product).toList());
	}

	private static AdBrand brand(Brand b) {
		var t = b.tone();
		var d = b.design();
		return new AdBrand(b.id(), b.name(), b.target(), t == null ? null : new AdBrand.Tone(t.honorific(), t.emoji(), t.personality()),
				b.category() == null ? null : AdBrand.Category.valueOf(b.category().name()), b.forbiddenTerms(), d == null ? null :
				new AdBrand.Design(d.primaryColor(), d.font(), d.logoAssetId(), d.photoUse(), d.textLayout(), d.showPrice(), d.cutout(), d.cardStyle()));
	}

	private static AdProduct product(Product p) {
		return p == null ? null : new AdProduct(p.id(), p.brandId(), p.name(), p.price(), p.salesUrl(), p.target(), p.genre(), p.specs());
	}

	private static AdFact fact(BrandFact f) {
		return new AdFact(f.id(), f.code(), f.content(), f.evidence());
	}

	private static AdPhoto photo(Asset a) {
		return new AdPhoto(a.id(), a.brandId(), a.productId(), AdPhoto.Kind.valueOf(a.kind().name()), a.storagePath(), a.contentType(), a.originalName(), a.focus());
	}

	@Override
	public void setTarget(UserId user, UUID productId, String target) {
		products.setTarget(user, productId, target);
	}

	@Override
	public void setGenre(UserId user, UUID productId, String genre) {
		products.setGenre(user, productId, genre);
	}

	@Override
	public void touch(UserId user, UUID productId) {
		products.touch(user, productId);
	}

	@Override
	public void touchBrand(UserId user, UUID brandId) {
		brands.touch(user, brandId);
	}

	@Override
	public boolean setFactEvidence(UserId user, UUID productId, String code, String evidence) {
		return products.setFactEvidence(user, productId, code, evidence);
	}

	/**
	 * 광고에서 고른 말투·색을 브랜드에 기억해 다음 광고의 기본값으로 쓴다 (안 고르면 지난번 그대로, 처음이면 기본값).
	 * 브랜드 등록에서 따로 입력받지 않아도 되는 이유.
	 */
	@Override
	public void rememberLook(UserId user, UUID brandId, String tone, Look look) {
		if (tone == null && look.isEmpty()) return;
		brands.find(user, brandId).ifPresent(b -> {
			var old = b.tone();
			var newTone = new Brand.Tone(look.honorific() != null ? look.honorific() : old == null || old.honorific(),
					look.emoji() != null ? look.emoji() : old != null && old.emoji(),
					tone != null ? tone : old == null ? null : old.personality());
			var d = b.design() == null ? new Brand.Design(null, null, null) : b.design();
			var design = new Brand.Design(look.color() != null ? look.color() : d.primaryColor(), d.font(), d.logoAssetId(),
					look.photoUse() != null ? look.photoUse() : d.photoUse(),
					look.creativeChoice() == null && look.textLayout() != null ? look.textLayout() : d.textLayout(),
					look.showPrice() != null ? look.showPrice() : d.showPrice(), look.cutout() != null ? look.cutout() : d.cutout(),
					look.cardStyle() != null ? look.cardStyle().name() : d.cardStyle());
			brands.update(user, brandId, new Brand(null, b.name(), b.target(), newTone, b.category(), b.forbiddenTerms(), design, b.requiredNotices()));
		});
	}
}
