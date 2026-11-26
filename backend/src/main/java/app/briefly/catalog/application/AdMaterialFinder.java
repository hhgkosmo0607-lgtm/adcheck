package app.briefly.catalog.application;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

import app.briefly.ad.domain.context.AdContext;
import app.briefly.ad.domain.context.AdMaterial;
import app.briefly.catalog.application.port.FactSuggesterAi;
import app.briefly.catalog.application.port.PhotoReader;
import app.briefly.catalog.application.port.SalesPageReader;
import app.briefly.shared.application.port.AiUsageStore;
import app.briefly.shared.domain.UserId;
import app.briefly.shared.domain.ai.AiUsageEntry.Outcome;
import app.briefly.shared.domain.ai.LlmUsage;
import app.briefly.shared.domain.ai.Stage;

/** 광고 한 편에 한 번만 후보를 추출한다. 읽기·AI 실패는 광고 제작을 막지 않는다. */
public class AdMaterialFinder {
	private final PhotoReader photos;
	private final SalesPageReader pages;
	private final FactSuggesterAi ai;
	private final AiUsageStore usage;

	public AdMaterialFinder(PhotoReader photos, SalesPageReader pages, FactSuggesterAi ai, AiUsageStore usage) {
		this.photos = photos;
		this.pages = pages;
		this.ai = ai;
		this.usage = usage;
	}

	public List<AdMaterial> find(UserId user, UUID requestId, AdContext ctx) {
		// 여러 제품도 한 입력으로 모아 AI는 한 번만 부른다.
		String page = ctx.products().stream().map(p -> readPage(p.salesUrl()))
				.filter(t -> t != null && !t.isBlank()).collect(Collectors.joining("\n"));
		List<PhotoReader.Photo> images = readPhotos(ctx);
		if (page.isBlank() && images.isEmpty()) return List.of();
		try {
			var reply = ai.suggest(ctx, page.isBlank() ? null : page, images);
			record(user, requestId, ctx, reply.usages(), Outcome.SUCCEEDED);
			return AdMaterial.select(reply.suggestions().stream().map(s -> new AdMaterial(s.content(),
					AdMaterial.Source.valueOf(s.source().name()), s.quote())).toList(), ctx.facts());
		} catch (FactSuggesterAi.Failed e) {
			record(user, requestId, ctx, e.usages(), Outcome.FAILED);
			return List.of();
		} catch (RuntimeException e) {
			return List.of();
		}
	}

	private String readPage(String url) {
		if (url == null || url.isBlank()) return null;
		try { return pages.read(url).text(); }
		catch (RuntimeException e) { return null; }
	}

	private List<PhotoReader.Photo> readPhotos(AdContext ctx) {
		if (ctx.photos().isEmpty()) return List.of();
		try { return photos.photos(ctx); }
		catch (RuntimeException e) { return List.of(); }
	}

	private void record(UserId user, UUID requestId, AdContext ctx, List<LlmUsage> usages, Outcome outcome) {
		var materialsUsage = usages.stream().map(u -> u.withStage(Stage.MATERIALS)).toList();
		usage.record(user, requestId, null, ctx.product() == null ? null : ctx.product().id(), materialsUsage, outcome);
	}
}
