package app.adcheck.ad.application.photo;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import app.adcheck.ad.application.photo.PhotoPlanner;
import app.adcheck.ad.application.port.PhotoFocusFinder;
import app.adcheck.ad.application.port.PhotoSource;
import app.adcheck.ad.domain.Brief;
import app.adcheck.ad.domain.CopyResult;
import app.adcheck.ad.domain.render.LayoutSeed;
import app.adcheck.ad.domain.context.AdContext;
import app.adcheck.ad.domain.context.AdPhoto;
import app.adcheck.ad.domain.look.Look;
import app.adcheck.ad.domain.photo.PhotoPlan;
import app.adcheck.ad.domain.render.RenderInput;
import app.adcheck.shared.domain.PhotoFocus;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.ai.AiCaller;

/** 카드에 들어갈 이미지(제품 사진·로고)를 저장소에서 읽는다. 처음 만들 때와 문장을 고쳐 다시 그릴 때 같이 쓴다. */
public class CardImages {

	private static final Logger log = LoggerFactory.getLogger(CardImages.class);

	private final PhotoSource storage;
	/** 누끼(배경 지우기)는 보류 중: 코드는 두고 서비스에서는 끈다 (adcheck.cutout.enabled=true로 켬). 단색 배경만 지울 수 있어서 */
	private final boolean cutoutEnabled;
	/** 제품 위치를 모르는 예전 사진의 위치 찾기. null이면 찾지 않는다 */
	private final PhotoFocusFinder focus;

	public CardImages(PhotoSource storage, boolean cutoutEnabled) {
		this(storage, cutoutEnabled, null);
	}

	public CardImages(PhotoSource storage, boolean cutoutEnabled, PhotoFocusFinder focus) {
		this.storage = storage;
		this.cutoutEnabled = cutoutEnabled;
		this.focus = focus;
	}

	/** 제품 사진. 사용자가 정한 순서대로(맨 앞이 대표), AI에 보낼 수 있는 만큼만 (메모리·비용). */
	public List<PhotoPlanner.Photo> photos(AdContext ctx) {
		return photos(ctx, true);
	}

	public List<PhotoPlanner.Photo> photos(AdContext ctx, boolean aiPicksPhotos) {
		if (aiPicksPhotos && ctx.products().size() > 1) {
			var chosen = new ArrayList<AdPhoto>();
			ctx.photos().stream().filter(a -> a.productId() == null).limit(3).forEach(chosen::add);
			for (int round = 0; round < 15 && chosen.size() < PhotoPlanner.MAX_PHOTOS; round++) {
				for (var product : ctx.products()) {
					var pool = ctx.photos().stream().filter(a -> product.id().equals(a.productId())).toList();
					if (round < pool.size() && chosen.size() < PhotoPlanner.MAX_PHOTOS) chosen.add(pool.get(round));
				}
			}
			return chosen.stream().map(a -> new PhotoPlanner.Photo(a, storage.get(a.storagePath()))).toList();
		}
		return ctx.photos().stream()
				.limit(PhotoPlanner.MAX_PHOTOS)
				.map(a -> new PhotoPlanner.Photo(a, storage.get(a.storagePath())))
				.toList();
	}

	/**
	 * 사진 고르기 결과(카드 → 사진)를 렌더러 입력으로. 제품 위치도 같이 넘긴다. 그사이 지운 사진은 빠진다.
	 * 제품 위치를 모르는 예전 사진은 여기서 한 번 찾아 저장한다 (사진마다 AI 한 번, 동시에).
	 */
	public Map<Integer, RenderInput.Image> forCards(UserId user, PhotoPlan plan, AdContext ctx) {
		Map<Integer, RenderInput.Image> out = new HashMap<>();
		if (plan == null) return out;
		Map<UUID, AdPhoto> byId = new HashMap<>();
		ctx.assets().forEach(a -> byId.put(a.id(), a));
		Map<UUID, RenderInput.Image> loaded = new HashMap<>();
		plan.cards().forEach((card, id) -> {
			AdPhoto a = byId.get(id);
			if (a == null) return;
			loaded.computeIfAbsent(id, k -> new RenderInput.Image(storage.get(a.storagePath()), a.contentType(), a.focus()));
		});
		fillFocus(user, byId, loaded);
		plan.cards().forEach((card, id) -> {
			if (loaded.containsKey(id)) out.put(card, loaded.get(id));
		});
		return out;
	}

	/** 제품 위치가 없는 사진의 위치를 찾아 채운다. 실패하면 그 사진은 위치 없이 (칸 가운데로 자른다) */
	private void fillFocus(UserId user, Map<UUID, AdPhoto> byId, Map<UUID, RenderInput.Image> loaded) {
		if (focus == null || user == null) return;
		Map<UUID, Future<PhotoFocus>> found = new HashMap<>();
		try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
			loaded.forEach((id, image) -> {
				if (image.focus() == null && image.bytes() != null)
					found.put(id, pool.submit(() -> ScopedValue.where(AiCaller.USER, user).call(() -> focus.find(user, byId.get(id), image.bytes()))));
			});
			found.forEach((id, future) -> {
				try {
					PhotoFocus f = future.get();
					RenderInput.Image image = loaded.get(id);
					if (f != null) loaded.put(id, new RenderInput.Image(image.bytes(), image.contentType(), f));
				} catch (ExecutionException e) {
					log.warn("사진 제품 위치 찾기 실패, 가운데로 자릅니다: {}", e.getCause() == null ? e.getMessage() : e.getCause().getMessage());
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
				}
			});
		}
	}

	/** 카드 사진과, 누끼(배경 지운 PNG)를 넣은 카드 번호 */
	public record CardPhotos(Map<Integer, RenderInput.Image> photos, Set<Integer> cutoutCards) {
	}

	/**
	 * 사진 고르기 결과를 렌더러 입력으로. 누끼 옵션이면 배경이 한 색인 사진만 배경을 지운 PNG로 바꾼다
	 * (원본은 그대로 두고 누끼본은 원본 옆 경로에 저장해 다음에 다시 쓴다). 배경이 복잡한 사진은 원본 그대로.
	 */
	public CardPhotos forCards(UserId user, PhotoPlan plan, AdContext ctx, boolean cutout) {
		Map<Integer, RenderInput.Image> photos = forCards(user, plan, ctx);
		if (!cutout || !cutoutEnabled || plan == null) return new CardPhotos(photos, Set.of());
		Map<UUID, AdPhoto> byId = new HashMap<>();
		ctx.assets().forEach(a -> byId.put(a.id(), a));
		Map<Integer, RenderInput.Image> out = new HashMap<>(photos);
		Set<Integer> cut = new HashSet<>();
		Map<UUID, RenderInput.Image> made = new HashMap<>();
		plan.cards().forEach((card, id) -> {
			AdPhoto a = byId.get(id);
			if (a == null || !out.containsKey(card)) return;
			RenderInput.Image png = made.computeIfAbsent(id, k -> storage.cutout(a, out.get(card)));
			if (png.bytes() != null) {
				out.put(card, png);
				cut.add(card);
			}
		});
		return new CardPhotos(out, cut);
	}

	/** 광고 옵션 중 그리기에 쓰는 것. 혼합형 상세 카드의 표는 브리프에 저장한 상세 정보 사본으로 그린다 */
	public static RenderInput.Options options(Brief brief, Set<Integer> cutoutCards) {
		Look l = brief.look() == null ? Look.NONE : brief.look();
		var layout = brief.mixedLayout();
		return new RenderInput.Options(RenderInput.TextLayout.of(l.textLayoutOrDefault().name()), l.showPriceOrDefault(), cutoutCards,
				l.creativeChoice(), l.extras(), layout == null ? null : layout.specs(), l.cardStyle());
	}

	/** 처음 제작과 버전 편집에 같은 재료·옵션을 쓴다. */
	public RenderInput renderInput(CopyResult copy, Brief brief, AdContext ctx, CardPhotos photos, UUID requestId) {
		return new RenderInput(copy, ctx.brand().withColor(brief.look().color()), ctx.product(),
				photos.photos(), logo(ctx), LayoutSeed.of(requestId), brief.genre().screenCapture(),
				options(brief, photos.cutoutCards()));
	}

	public RenderInput.Image logo(AdContext ctx) {
		var design = ctx.brand().design();
		UUID logoId = design == null ? null : design.logoAssetId();
		return ctx.assets().stream()
				.filter(a -> a.kind() == AdPhoto.Kind.LOGO && (logoId == null || a.id().equals(logoId)))
				.findFirst()
				.map(a -> new RenderInput.Image(storage.get(a.storagePath()), a.contentType()))
				.orElse(null);
	}
}
