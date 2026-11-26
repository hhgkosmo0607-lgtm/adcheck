package app.briefly.catalog.application;

import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import app.briefly.ad.application.port.CatalogReader;
import app.briefly.catalog.application.port.FactSuggesterAi;
import app.briefly.catalog.application.port.PhotoReader;
import app.briefly.catalog.application.port.ProductStore;
import app.briefly.catalog.application.port.SalesPageReader;
import app.briefly.catalog.domain.Product;
import app.briefly.shared.application.port.AiUsageStore;
import app.briefly.shared.domain.ai.AiUsageEntry.Outcome;
import app.briefly.shared.domain.UserId;
import app.briefly.shared.domain.error.NotFoundException;

/** 간편 모드의 장점 찾기: 판매 페이지(있으면)와 제품 사진을 읽어 장점 후보를 낸다. 저장은 사용자가 고른 것만. */
public class FactFinder {

	private static final Logger log = LoggerFactory.getLogger(FactFinder.class);

	private final AiUsageStore usage;
	private final ProductStore products;
	private final CatalogReader catalog;
	private final PhotoReader images;
	private final SalesPageReader salesPage;
	private final FactSuggesterAi suggester;

	public FactFinder(ProductStore products, CatalogReader catalog, PhotoReader images, SalesPageReader salesPage,
			FactSuggesterAi suggester, AiUsageStore usage) {
		this.usage = usage;
		this.products = products;
		this.catalog = catalog;
		this.images = images;
		this.salesPage = salesPage;
		this.suggester = suggester;
	}

	/**
	 * @param pageRead 판매 페이지 글을 읽었는지
	 * @param note     화면에 보여줄 안내 (페이지를 못 읽은 이유, AI 실패 등). 없으면 null
	 */
	public record Found(List<FactSuggesterAi.Suggestion> suggestions, boolean pageRead, String note) {
	}

	public Found find(UserId user, UUID productId) {
		Product product = products.find(user, productId).orElseThrow(() -> new NotFoundException("제품"));
		var ctx = catalog.context(user, product.id());
		var photos = images.photos(ctx);
		SalesPageReader.Result page = salesPage.read(product.salesUrl());
		if (!page.ok() && photos.isEmpty()) {
			return new Found(List.of(), false, page.problem() != null ? page.problem() + ". 사진을 올리면 사진으로도 찾아요"
					: "판매 링크나 사진이 있어야 장점을 찾을 수 있어요");
		}
		try {
			var reply = suggester.suggest(ctx, page.text(), photos);
			usage.record(user, null, null, productId, reply.usages(), Outcome.SUCCEEDED);
			var found = reply.suggestions();
			String note = page.problem();
			if (found.isEmpty()) note = (note == null ? "" : note + ". ") + "확실한 장점을 찾지 못했어요. 직접 적어주세요";
			return new Found(found, page.ok(), note);
		} catch (FactSuggesterAi.Failed e) {
			usage.record(user, null, null, productId, e.usages(), Outcome.FAILED);
			log.warn("장점 찾기 실패 product={}: {}", productId, e.getMessage());
			return new Found(List.of(), page.ok(), "AI가 지금 응답하지 않아요. 잠시 뒤 다시 찾거나 직접 적어주세요");
		}
	}
}
