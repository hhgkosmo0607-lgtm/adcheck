package app.briefly.catalog.application;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import app.briefly.catalog.application.ManageProducts.PhotoView;
import app.briefly.catalog.application.port.BrandStore;
import app.briefly.catalog.application.port.ImageInspector;
import app.briefly.catalog.application.port.PhotoFiles;
import app.briefly.catalog.domain.Asset;
import app.briefly.catalog.domain.Brand;
import app.briefly.catalog.domain.PhotoRules;
import app.briefly.shared.domain.UserId;
import app.briefly.shared.domain.error.BadRequestException;
import app.briefly.shared.domain.error.NotFoundException;

/**
 * 브랜드 설정. 처음에는 이름만 받고(나머지는 기본값), 말투·색·로고·금지 표현은 필요할 때 채운다.
 * 제품·사진·장점은 ProductController (새 광고 화면에서 올린다).
 */

public class ManageBrands {

	private final BrandStore brands;
	private final PhotoFiles uploads;
	private final ImageInspector images;

	public ManageBrands(BrandStore brands, PhotoFiles uploads, ImageInspector images) {
		this.brands = brands;
		this.uploads = uploads;
		this.images = images;
	}

	public record BrandInput(
			String name,
			String target,
			Brand.Tone tone,
			Brand.Category category,
			List<String> forbiddenTerms,
			Brand.Design design,
			/** 필수 고지. 보내지 않으면(null) 수정할 때 저장된 값을 그대로 둔다 */
			List<String> requiredNotices) {

		public BrandInput(String name, String target, Brand.Tone tone, Brand.Category category, List<String> forbiddenTerms,
				Brand.Design design) {
			this(name, target, tone, category, forbiddenTerms, design, null);
		}

		Brand toBrand() {
			return new Brand(null, name, target, tone, category, forbiddenTerms, design, requiredNotices);
		}
	}

	public record BrandDetail(Brand brand, String logoUrl) {
	}

	/** 목록 화면도 로고를 보여 주도록 브랜드마다 로고 주소를 붙인다 (로고가 없으면 null). */
	public List<BrandDetail> list(UserId user) {
		return brands.list(user).stream().map(b -> detail(user, b)).toList();
	}

	public Brand create(UserId user, BrandInput input) {
		validate(input);
		UUID id = brands.insert(user, input.toBrand());
		return brands.find(user, id).orElseThrow();
	}

	public BrandDetail get(UserId user, UUID id) {
		return detail(user, require(user, id));
	}

	/** 로고는 따로 올리므로, 수정할 때 보낸 디자인에 로고가 없으면 기존 로고를 유지한다. */

	public Brand update(UserId user, UUID id, BrandInput input) {
		validate(input);
		Brand current = require(user, id);
		UUID logo = current.design() == null ? null : current.design().logoAssetId();
		var d = input.design();
		// 브랜드 화면은 색·글꼴·로고만 고친다. 광고 옵션(마지막으로 고른 값)은 그대로 둔다
		var old = current.design();
		var design = old == null ? new Brand.Design(d == null ? null : d.primaryColor(), d == null ? null : d.font(), logo)
				: new Brand.Design(d == null ? null : d.primaryColor(), d == null ? null : d.font(), logo, old.photoUse(),
						old.textLayout(), old.showPrice(), old.cutout(), old.cardStyle());
		brands.update(user, id, new Brand(null, input.name(), input.target(), input.tone(), input.category(),
				input.forbiddenTerms(), design, input.requiredNotices()));
		return brands.find(user, id).orElseThrow();
	}

	public BrandDetail uploadLogo(UserId user, UUID id, PhotoFiles.Upload file) {
		Brand brand = require(user, id);
		var stored = uploads.store(user, "brands/" + id + "/logo", file);
		UUID assetId = brands.addAsset(user, id, null, Asset.Kind.LOGO, stored.path(), stored.contentType(),
				file.originalName());
		removeLogo(user, brand);
		brands.setLogo(user, id, assetId);
		return detail(user, require(user, id));
	}

	/** 제품에 묶이지 않는 주제 정보글의 참고 사진. */

	public PhotoView uploadTopicPhoto(UserId user, UUID id, PhotoFiles.Upload file) {
		require(user, id);
		PhotoRules.extension(file.contentType());
		var size = images.size(file.bytes(), file.contentType());
		if (size != null) PhotoRules.requireSize(size.width(), size.height());
		var stored = uploads.store(user, "brands/" + id + "/topics", file);
		UUID assetId = brands.addAsset(user, id, null, Asset.Kind.SCENE, stored.path(), stored.contentType(), file.originalName());
		return new PhotoView(assetId, Asset.Kind.SCENE, file.originalName(),
				uploads.url(stored.path(), Duration.ofHours(1)));
	}

	public void deleteLogo(UserId user, UUID id) {
		removeLogo(user, require(user, id));
		brands.setLogo(user, id, null);
	}

	private void removeLogo(UserId user, Brand brand) {
		UUID old = brand.design() == null ? null : brand.design().logoAssetId();
		if (old == null) return;
		brands.asset(user, old).ifPresent(a -> {
			brands.deleteAsset(user, a.id());
			uploads.delete(a.storagePath());
		});
	}

	private BrandDetail detail(UserId user, Brand brand) {
		UUID logo = brand.design() == null ? null : brand.design().logoAssetId();
		String url = logo == null ? null
				: brands.asset(user, logo).map(a -> uploads.url(a.storagePath(), Duration.ofHours(1))).orElse(null);
		return new BrandDetail(brand, url);
	}

	private Brand require(UserId user, UUID id) {
		return brands.find(user, id).orElseThrow(() -> new NotFoundException("브랜드"));
	}

	private static void validate(BrandInput input) {
		if (input.category() != null && input.category() != Brand.Category.GENERAL) {
			throw new BadRequestException("지금은 일반 품목(패션, 잡화, 생활용품)만 받고 있습니다");
		}
		var notices = input.toBrand().requiredNotices();
		if (notices != null && notices.size() > Brand.MAX_NOTICES)
			throw new BadRequestException("필수 고지는 " + Brand.MAX_NOTICES + "개까지 둘 수 있어요");
		if (notices != null && notices.stream().anyMatch(n -> n.length() > Brand.MAX_NOTICE_LENGTH))
			throw new BadRequestException("필수 고지 한 줄은 " + Brand.MAX_NOTICE_LENGTH + "자까지 적을 수 있어요");
		var design = input.design();
		if (design != null && design.primaryColor() != null && !design.primaryColor().matches("#[0-9a-fA-F]{6}")) {
			throw new BadRequestException("브랜드 색은 #RRGGBB 형식이어야 합니다");
		}
	}
}
