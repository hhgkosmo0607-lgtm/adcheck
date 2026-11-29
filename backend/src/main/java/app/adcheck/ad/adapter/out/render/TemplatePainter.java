package app.adcheck.ad.adapter.out.render;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.ScreenshotType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import app.adcheck.ad.application.port.RenderException;
import app.adcheck.ad.domain.CardCopy;
import app.adcheck.ad.domain.CardRole;
import app.adcheck.ad.domain.CopyResult;
import app.adcheck.ad.domain.render.LayoutChoice;
import app.adcheck.ad.domain.render.LayoutSpec;
import app.adcheck.ad.domain.render.Palette;
import app.adcheck.ad.domain.render.PhotoFit;
import app.adcheck.ad.domain.render.PhotoPlacement;
import app.adcheck.ad.domain.render.PhotoRoom;
import app.adcheck.ad.domain.render.PhotoShape;
import app.adcheck.ad.domain.render.PlacementPolicy;
import app.adcheck.ad.domain.render.RenderInput;

/** 기본 틀의 배치·색을 고르고 넘침에 따라 다시 그린다. */
final class TemplatePainter {
	private static final Logger log = LoggerFactory.getLogger(CardRenderer.class);
	private final Chromium chromium;
	private final String css;

	TemplatePainter(Chromium chromium, String css) {
		this.chromium = chromium;
		this.css = css;
	}

	/** 테스트용: 모든 변형을 직접 지정해 그려 본다 */
	record Overrides(List<String> layouts, String style) {}

	List<byte[]> render(RenderInput in, Overrides overrides) {
		CopyResult copy = in.copy();
		LengthCheck.checkLengths(copy, in.options().creativeChoice());
		List<String> layoutOverride = overrides == null ? null : overrides.layouts();
		String styleOverride = overrides == null ? null : overrides.style();
		String chosen = in.brand().design() == null ? null : in.brand().design().primaryColor();
		Palette colors = Palette.forBrand(chosen);

		CardFiles files = new CardFiles();
		String logoUrl = files.logo(in);
		Map<CardRole, Integer> ordinals = new HashMap<>();
		LayoutChoice choice = new LayoutChoice(in.layoutSeed());
		List<String> layouts = copy.template().usesRoleSlots() ? Collections.nCopies(copy.cards().size(), "fixed") : layoutOverride != null ? layoutOverride
				: choice.pick(copy.cards(), i -> in.cardPhotos().containsKey(i));

		String style = styleOverride != null ? styleOverride : choice.style(copy.template());
		List<byte[]> out = new ArrayList<>();
		try (BrowserContext context = chromium.newContext()) {
			context.route(CardHtml.ORIGIN + "/**", route -> chromium.serve(route, files.files()));
			Page page = context.newPage();
			// 표지 사진(없으면 첫 사진)에서 자동 색을 뽑는다. 배경 사진은 카드마다 따로 고른다.
			RenderInput.Image main = files.main(in);
			if (chosen == null && main != null) {
				String fromPhoto = PhotoPalette.from(page, files.files(), main);
				if (fromPhoto != null) colors = Palette.forBrand(fromPhoto);
			}
			if (in.options().cardStyle() != null) colors = in.options().cardStyle().palette(colors, chosen);
			List<PhotoPlacement> previous = new ArrayList<>();
			for (CardCopy card : copy.cards()) {
				String backdropUrl = files.backdrop(in, card.index());
				String photoUrl = files.photo(in, card.index());
				int ordinal = ordinals.merge(card.role(), 1, Integer::sum);
				String layout = layouts.get(card.index() - 1);
				PhotoShape shape = photoUrl == null ? PhotoShape.UNKNOWN : PhotoSize.of(in.cardPhotos().get(card.index()));
				PhotoPlacement placement = PlacementPolicy.choose(copy.template(), card.role(), ordinal, photoUrl != null,
						shape, in.screens(), in.options(), card.index(), previous);
				// 글 칸은 글 양에 맞춰 줄되 사진 칸은 room 범위 안에서: 제품이 크게 잘리면 늘리고, 사진보다 길어지면 확대해 잘리므로 막는다
				// (사진 칸을 늘려 글이 넘치면 최소를 빼고 한 번 더)
				PhotoRoom room = new PhotoFit(placement, shape).room(copy.template(), in.options(), card.role());
				List<?> overflow = draw(page, files, card, ordinal, copy.cards().size(), in, colors, photoUrl, logoUrl, layout, backdropUrl, placement, style, room);
				if (!overflow.isEmpty() && room.least() > 0) {
					log.info("{}번 카드: 사진 칸을 늘리면 글자가 넘쳐 기본 크기로 그립니다", card.index());
					room = room.withoutLeast();
					overflow = draw(page, files, card, ordinal, copy.cards().size(), in, colors, photoUrl, logoUrl, layout, backdropUrl, placement, style, room);
				}
				if (!overflow.isEmpty() && placement.roomier() != placement) {
					// 좌우로 나눈 글 칸·옆 글 상자가 좁아 넘치면 위아래로 나눠 한 번 더
					log.info("{}번 카드: 사진 옆 글 칸에서 글자가 넘쳐 사진 아래에 씁니다", card.index());
					placement = placement.roomier();
					room = new PhotoFit(placement, shape).room(copy.template(), in.options(), card.role()).withoutLeast();
					overflow = draw(page, files, card, ordinal, copy.cards().size(), in, colors, photoUrl, logoUrl, layout, backdropUrl, placement, style, room);
				}
				if (!overflow.isEmpty() && styleOverride != null) {
					throw new RenderException(card.index() + "번 카드 글자가 칸을 넘칩니다: " + overflow);
				}
				if (!overflow.isEmpty() && !layout.equals("fixed") && !layout.equals(defaultLayout(photoUrl != null))) {
					// 변형에서 글이 넘치면 기본 배치로 한 번 더 (변형 때문에 실패하지 않게)
					log.info("{}번 카드: '{}' 배치에서 글자가 넘쳐 기본 배치로 만듭니다", card.index(), layout);
					layout = defaultLayout(photoUrl != null);
					overflow = draw(page, files, card, ordinal, copy.cards().size(), in, colors, photoUrl, logoUrl, layout, backdropUrl, placement, style, room);
				}
				if (!overflow.isEmpty() && photoUrl != null && in.options().creativeChoice() == null && copy.template().canRemovePhotoForText()) {
					// 사진이 들어가 글 칸이 좁아져 넘치면, 실패시키지 않고 이 카드만 사진 없이 만든다
					log.info("{}번 카드: 사진을 넣으면 글자가 넘쳐 사진 없이 만듭니다", card.index());
					placement = PhotoPlacement.NONE;
					overflow = draw(page, files, card, ordinal, copy.cards().size(), in, colors, null, logoUrl, "left", backdropUrl, placement, style, PhotoRoom.ANY);
				}
				if (!overflow.isEmpty()) {
					throw new RenderException(card.index() + "번 카드 글자가 칸을 넘칩니다: " + overflow);
				}
				previous.add(placement);
				out.add(page.screenshot(new Page.ScreenshotOptions().setType(ScreenshotType.JPEG).setQuality(92)
						.setFullPage(false)));
			}
		}
		return out;
	}

	/** 카드 한 장을 그리고, 칸을 넘친 글이 있으면 그 목록을 돌려준다. */
	private List<?> draw(Page page, CardFiles files, CardCopy card, int ordinal, int total,
			RenderInput in, Palette colors, String photoUrl, String logoUrl, String layout, String backdropUrl,
			PhotoPlacement placement, String style, PhotoRoom room) {
		String html = CardHtml.build(css, card, ordinal, total, in.brand(), in.product(), colors, photoUrl, logoUrl, layout,
				in.copy().template(), backdropUrl, placement, in.options(), style);
		// setContent는 about:blank 출처라 가로챈 주소의 이미지를 못 읽을 수 있어, 같은 출처의 페이지로 연다
		page.navigate(files.html(html));
		page.evaluate(PageScripts.READY);
		if (room.limits()) page.evaluate(PageScripts.PHOTO_SHARE, List.of(room.least(), room.most()));
		// 넘치는 칸은 글자를 조금씩 줄여 맞춘 뒤 검사한다
		page.evaluate(PageScripts.FIT);
		// 좌우로 나눈 글 칸은 줄바꿈된 글 폭까지 좁혀 남는 너비를 사진 칸에 준다
		page.evaluate(PageScripts.HUG);
		// 글을 맞춘 뒤 글 칸이 글에 맞춰 줄고 사진 칸 크기가 정해지면, 그 크기로 제품 쪽으로 자른다
		if (photoUrl != null) focusPhoto(page, placement, in.cardPhotos().get(card.index()));
		var photo = in.cardPhotos().get(card.index());
		var focus = photo == null ? null : photo.focus();
		Object brandPosition = page.evaluate(PageScripts.COVER_BRAND, focus == null ? null : List.of(focus.x(), focus.y(), focus.w(), focus.h()));
		// 브랜드를 글 칸으로 옮겼으면 늘어난 글 묶음을 다시 맞춘다.
		if ("in-band".equals(brandPosition)) {
			page.evaluate(PageScripts.FIT);
			page.evaluate(PageScripts.HUG);
			if (photoUrl != null) focusPhoto(page, placement, photo);
		}
		// 혼합형 장점의 가로로 넓은 사진은 전체를 보이고 남는 곳을 흐린 같은 사진으로 채운다
		if (photoUrl != null && card.role().adaptsPhotoPanel()) page.evaluate(PageScripts.WIDE_FILL, LayoutSpec.WIDE_FILL);
		page.evaluate(PageScripts.SOLID_CONTRAST);
		page.evaluate(PageScripts.CAPTION_CONTRAST);
		Object overflow = page.evaluate(PageScripts.OVERFLOW);
		return overflow instanceof List<?> list ? list : List.of();
	}

	/**
	 * 제품 위치를 아는 사진은 제품과 둘레 여백이 칸에 들어가게 글 없는 쪽으로 자르고, 안 들어가면 사진 전체를 보인다 ({@link PhotoFit#fit}).
	 * 위치를 모르면 CSS 기본(가운데, 꽉 채운 카드는 위쪽) 그대로
	 */
	private static void focusPhoto(Page page, PhotoPlacement placement, RenderInput.Image photo) {
		if (photo == null || photo.focus() == null || !placement.crops()) return;
		if (!(page.evaluate(PageScripts.PHOTO_SIZE) instanceof List<?> size) || size.size() != 4) return;
		double frameW = number(size.get(0)), frameH = number(size.get(1));
		var shape = new PhotoShape((int) number(size.get(2)), (int) number(size.get(3)), photo.focus());
		if (frameW <= 0 || frameH <= 0 || !shape.focused()) return;
		var fit = new PhotoFit(placement, shape).fit(frameW, frameH);
		page.evaluate(PageScripts.PHOTO_FIT, List.of(fit.cssFit(), fit.cssPosition()));
	}

	private static double number(Object value) {
		return value instanceof Number n ? n.doubleValue() : 0;
	}

	private static String defaultLayout(boolean photo) {
		return photo ? "top" : "left";
	}
}
