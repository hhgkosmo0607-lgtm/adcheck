package app.adcheck.ad.adapter.out.render;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import jakarta.annotation.PreDestroy;
import org.springframework.core.io.ClassPathResource;

import app.adcheck.ad.application.port.CardPainter;
import app.adcheck.ad.domain.CardRole;
import app.adcheck.ad.domain.context.AdBrand;
import app.adcheck.ad.domain.context.AdProduct;
import app.adcheck.ad.domain.render.CardDesign;
import app.adcheck.ad.domain.render.RenderInput;

/**
 * 카피 JSON → 카드 JPEG (1080×1350, 4:5). 디자인은 HTML/CSS, 실행은 Playwright(크로미움).
 * 칸별 최대 글자 수를 넘거나 화면에서 글자가 넘치면 실패로 처리한다.
 */
public class CardRenderer implements CardPainter {
	private final Chromium chromium;
	private final TemplatePainter template;
	private final DesignPainter design;

	public CardRenderer() {
		String css;
		try {
			css = new ClassPathResource("render/card.css").getContentAsString(StandardCharsets.UTF_8);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		chromium = new Chromium();
		template = new TemplatePainter(chromium, css);
		design = new DesignPainter(chromium);
	}

	public synchronized List<byte[]> render(RenderInput in) {
		return template.render(in, null);
	}

	/**
	 * AI 디자인으로 그린 결과. problems가 비어 있으면 모든 카드를 그린 것이고, 아니면 카드 번호별로 고칠 점이 있다
	 * (이때 jpegs는 쓰지 않는다).
	 */
	public synchronized Designed renderDesigned(RenderInput in, CardDesign design) {
		return this.design.renderDesigned(in, design);
	}

	/** AI 디자인에서 쓸 수 있는 채울 자리와 그 값 (값이 없는 자리는 빠진다). 디자인을 짤 때 자리 이름 목록으로도 쓴다 */
	public static Map<String, Object> fills(AdBrand brand, AdProduct product,
			int index, int total, int ordinal, CardRole role, boolean showPrice) {
		return CardFills.fills(brand, product, index, total, ordinal, role, showPrice);
	}

	/** 테스트용: 글 모양을 지정하고, 배치를 바꾸거나 사진을 빼기 전에 넘침을 실패로 처리한다. */
	synchronized List<byte[]> renderWithStyle(RenderInput in, String style) {
		return template.render(in, new TemplatePainter.Overrides(null, style));
	}

	synchronized List<byte[]> renderWithLayouts(RenderInput in, List<String> layouts) {
		return template.render(in, new TemplatePainter.Overrides(layouts, null));
	}

	@PreDestroy
	public synchronized void close() {
		chromium.close();
	}
}
