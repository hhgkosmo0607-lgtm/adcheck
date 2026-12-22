package app.adcheck.catalog.application;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import app.adcheck.ad.application.port.CatalogReader;
import app.adcheck.ad.domain.Genre;
import app.adcheck.ad.domain.context.AdBrand;
import app.adcheck.ad.domain.context.AdContext;
import app.adcheck.ad.domain.context.AdFact;
import app.adcheck.ad.domain.context.AdPhoto;
import app.adcheck.ad.domain.context.AdProduct;
import app.adcheck.ad.domain.context.RetiredFact;
import app.adcheck.catalog.application.api.ProductSheet;
import app.adcheck.catalog.application.api.ProductSheets;
import app.adcheck.shared.domain.UserId;

/**
 * 글 모듈(page)이 읽는 제품 재료를 광고와 같은 조회(CatalogReader)로 만든다.
 * 확정 사실·사진 순서·로고 빼기·타깃·가격 표시는 광고와 같은 기준이어야 해서 조회를 새로 만들지 않고 바꿔 담기만 한다.
 */
public class CatalogForPages implements ProductSheets {

	private final CatalogReader catalog;

	public CatalogForPages(CatalogReader catalog) {
		this.catalog = catalog;
	}

	@Override
	public ProductSheet sheet(UserId user, UUID productId) {
		return sheet(catalog.context(user, productId));
	}

	@Override
	public boolean exists(UserId user, UUID productId) {
		return catalog.findProduct(user, productId).isPresent();
	}

	@Override
	public List<ProductSheet.RetiredFact> retiredFacts(UserId user, UUID productId) {
		return catalog.retiredFacts(user, productId).stream().map(CatalogForPages::retired).toList();
	}

	@Override
	public Optional<String> brandColor(UserId user, UUID brandId) {
		return catalog.findBrand(user, brandId).map(AdBrand::design).map(AdBrand.Design::primaryColor);
	}

	/** 광고 재료를 글 재료로 바꿔 담는다 (시험에서도 같은 견본을 쓰려고 공개) */
	public static ProductSheet sheet(AdContext ctx) {
		return new ProductSheet(brand(ctx.brand()), product(ctx.product(), ctx.target()),
				ctx.facts().stream().map(CatalogForPages::fact).toList(),
				ctx.photos().stream().map(CatalogForPages::photo).toList());
	}

	public static ProductSheet.RetiredFact retired(RetiredFact r) {
		return new ProductSheet.RetiredFact(fact(r.old()), r.current() == null ? null : fact(r.current()));
	}

	private static ProductSheet.Brand brand(AdBrand b) {
		var t = b.tone();
		return new ProductSheet.Brand(b.id(), b.name(), t == null ? null : new ProductSheet.Tone(t.honorific(), t.emoji(), t.personality()),
				b.forbiddenTerms(), b.design() == null ? null : b.design().primaryColor());
	}

	private static ProductSheet.Product product(AdProduct p, String target) {
		return new ProductSheet.Product(p.id(), p.brandId(), p.name(), p.price(), p.displayPrice(), p.salesUrl(), target, p.specs(),
				Genre.stored(p.genre()).productLine());
	}

	public static ProductSheet.Fact fact(AdFact f) {
		return new ProductSheet.Fact(f.id(), f.code(), f.content(), f.evidence());
	}

	private static ProductSheet.Photo photo(AdPhoto p) {
		return new ProductSheet.Photo(p.id(), p.storagePath(), p.contentType(), p.needsAnalysis());
	}
}
