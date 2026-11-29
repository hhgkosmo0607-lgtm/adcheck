package app.adcheck.ad.adapter.out.render;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import app.adcheck.ad.application.port.CardPainter.Designed;
import app.adcheck.ad.domain.CardCopy;
import app.adcheck.ad.domain.CardRole;
import app.adcheck.ad.domain.CardSpec;
import app.adcheck.ad.domain.CopyResult;
import app.adcheck.ad.domain.SlotCopy;
import app.adcheck.ad.domain.SlotSpec;
import app.adcheck.ad.domain.render.CardDesign;
import app.adcheck.ad.domain.render.RenderInput;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.ScreenshotType;

/** AI 디자인에 문장을 채우고 카드별 검사 결과를 돌려준다. */
final class DesignPainter {
	private final Chromium chromium;

	DesignPainter(Chromium chromium) { this.chromium = chromium; }

	/**
	 * AI가 짠 디자인({@link CardDesign})으로 그린다. 문장은 검수를 통과한 카피에서 그대로 채우고,
	 * 카드마다 검사(빠진 문장, AI가 직접 쓴 글자, 넘침·잘림·겹침, 너무 작은 글자, 캡처 위 글, 사진 어둡게 하기·빈 띠)를 한다.
	 */
	Designed renderDesigned(RenderInput in, CardDesign design) {
		CopyResult copy = in.copy();
		LengthCheck.checkLengths(copy, in.options().creativeChoice());
		List<CardSpec> specs = copy.specs(in.options().creativeChoice());
		CardFiles files = new CardFiles();
		String logoUrl = files.logo(in);
		List<byte[]> out = new ArrayList<>();
		Map<Integer, List<String>> problems = new TreeMap<>();
		Map<CardRole, Integer> ordinals = new HashMap<>();
		try (BrowserContext context = chromium.newContext()) {
			// AI가 쓴 페이지라 우리 주소 말고는 아무 데도 요청하지 못하게 한다
			context.route("**/*", route -> {
				if (route.request().url().startsWith(CardHtml.ORIGIN + "/")) chromium.serve(route, files.files());
				else route.abort();
			});
			Page page = context.newPage();
			for (int i = 0; i < copy.cards().size(); i++) {
				CardCopy card = copy.cards().get(i);
				// 화면 캡처는 글자가 많아 배경 질감으로 깔면 광고 글 뒤로 캡처 글자가 비친다
				String backdropUrl = in.screens() ? null : files.backdrop(in, card.index());
				CardSpec spec = specs.get(i);
				int ordinal = ordinals.merge(card.role(), 1, Integer::sum);
				var designed = design.card(card.index());
				if (designed.isEmpty()) {
					problems.put(card.index(), List.of(card.index() + "번 카드 디자인이 없습니다"));
					continue;
				}
				String photoUrl = files.photo(in, card.index());
				String vars = "--photo:" + cssUrl(photoUrl) + ";--backdrop:" + cssUrl(backdropUrl) + ";--logo:" + cssUrl(logoUrl);
				String html = DesignHtml.page(design.css(), designed.get().html(),
						"card-" + card.index() + " " + card.role().name().toLowerCase(), vars);
				page.navigate(files.html(html));

				Map<String, Object> slots = new HashMap<>();
				List<String> required = new ArrayList<>();
				for (SlotCopy s : card.slots()) {
					if (s.text() == null || s.text().isBlank()) continue;
					slots.put(s.name(), s.text());
					required.add(s.name());
				}
				boolean cta = card.role().carriesProduct();
				Map<String, Object> fills = CardFills.fills(in.brand(), in.product(), card, copy.cards().size(), ordinal,
						in.options().showPrice());
				List<String> requiredFills = new ArrayList<>();
				if (cta && fills.containsKey("product")) requiredFills.add("product");
				if (cta && fills.containsKey("price")) requiredFills.add("price");

				var fillArgs = new HashMap<String, Object>();
				fillArgs.put("slots", slots);
				fillArgs.put("fills", fills);
				fillArgs.put("photo", photoUrl);
				fillArgs.put("logo", logoUrl);
				fillArgs.put("backdrop", backdropUrl);
				List<String> found = new ArrayList<>(strings(page.evaluate(DesignHtml.FILL, fillArgs)));
				var checkArgs = new HashMap<String, Object>();
				checkArgs.put("required", required);
				checkArgs.put("requiredFills", requiredFills);
				checkArgs.put("slots", spec.slots().stream().map(SlotSpec::name).toList());
				// 쓸 수 있는 자리 이름 (값이 없는 자리는 비어 있을 뿐 잘못이 아니다: 판매 링크가 없는 제품의 link 등)
				checkArgs.put("fills", new ArrayList<>(CardFills.allowedFills(card.role(), in.options().showPrice())));
				// 화면 캡처, 또는 사용자가 '글 배치: 따로'를 고른 광고: 사진 위에 글을 올리지 않는다
				checkArgs.put("creativeLayout", photoUrl != null && !in.screens() && in.options().creativeChoice() != null
						? in.options().creativeChoice().layout().name() : "");
				checkArgs.put("screens", photoUrl != null
						&& (in.screens() || in.options().textLayout() == RenderInput.TextLayout.SEPARATE));
				// 사진 카드는 사진을 크게: 화면 캡처·'사진과 글 따로'·누끼 카드는 사진 칸을 나누므로 빼고
				boolean big = photoUrl != null && !in.screens() && !in.options().cutout(card.index())
						&& in.options().textLayout() != RenderInput.TextLayout.SEPARATE;
				checkArgs.put("photoMin", photoUrl != null && in.options().creativeChoice() != null
						? in.options().creativeChoice().photoMin() : big ? DesignLimits.MIN_PHOTO_AREA : 0);
				checkArgs.put("photoPath", photoUrl == null ? "" : photoUrl.substring(CardHtml.ORIGIN.length()));
				// 사진을 어둡게 깔고 글을 얹어도 되는 카드(구매 안내·혜택 조건), 잘리면 안 되는 사진(화면 캡처·누끼)
				checkArgs.put("darkenOk", card.role().purchaseInfo());
				checkArgs.put("photoWhole", in.screens() || in.options().cutout(card.index()));
				checkArgs.put("margin", DesignLimits.SAFE_MARGIN);
				checkArgs.put("minTitle", DesignLimits.MIN_TITLE);
				checkArgs.put("minText", DesignLimits.MIN_TEXT);
				checkArgs.put("minFill", DesignLimits.MIN_FILL);
				checkArgs.put("minContrast", DesignLimits.MIN_CONTRAST);
				found.addAll(strings(page.evaluate(DesignHtml.CHECK, checkArgs)));
				if (!found.isEmpty()) {
					problems.put(card.index(), found);
					continue;
				}
				out.add(page.screenshot(new Page.ScreenshotOptions().setType(ScreenshotType.JPEG).setQuality(92)
						.setFullPage(false)));
			}
		}
		return new Designed(problems.isEmpty() ? out : List.of(), problems);
	}

	private static String cssUrl(String url) {
		return url == null ? "none" : "url('" + url + "')";
	}

	private static List<String> strings(Object v) {
		if (!(v instanceof List<?> list)) return List.of();
		return list.stream().map(String::valueOf).toList();
	}
}
