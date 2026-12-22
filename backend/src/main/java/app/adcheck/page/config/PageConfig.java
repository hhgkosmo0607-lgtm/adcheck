package app.adcheck.page.config;

import java.time.Clock;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

import app.adcheck.catalog.application.api.ProductSheets;
import app.adcheck.page.adapter.out.render.DetailRenderer;
import app.adcheck.page.adapter.out.stock.PexelsPhotos;
import app.adcheck.page.application.BlogPhotos;
import app.adcheck.page.application.EditPage;
import app.adcheck.page.application.MakePage;
import app.adcheck.page.application.PageImages;
import app.adcheck.page.application.PageQueries;
import app.adcheck.page.application.PageRequests;
import app.adcheck.page.application.ReviewText;
import app.adcheck.page.application.port.PageFiles;
import app.adcheck.page.application.port.PagePainter;
import app.adcheck.page.application.port.PageStore;
import app.adcheck.page.application.port.PageWriterAi;
import app.adcheck.page.application.port.StockPhotos;
import app.adcheck.shared.application.port.AiUsageStore;
import app.adcheck.shared.application.port.DeletedFiles;
import app.adcheck.shared.application.port.IdGenerator;
import app.adcheck.shared.application.port.JobScheduler;
import app.adcheck.shared.application.port.OutputCredits;
import app.adcheck.shared.application.port.UnitOfWork;

/** 블로그 글·상세페이지 요청·제작·고치기·조회의 조립. */
@Configuration
public class PageConfig {

	@Bean
	PexelsPhotos pexelsPhotos(@Value("${ADCHECK_PEXELS_API_KEY:}") String key, JsonMapper mapper) {
		return new PexelsPhotos(key, mapper, Clock.systemUTC());
	}

	@Bean
	BlogPhotos blogPhotos(StockPhotos photos) {
		return new BlogPhotos(photos);
	}

	@Bean
	DetailRenderer pagePainter() {
		return new DetailRenderer();
	}

	@Bean
	PageImages pageImages(PagePainter painter, PageFiles files) {
		return new PageImages(painter, files);
	}

	@Bean
	PageRequests pageRequests(PageStore store, ProductSheets catalog, JobScheduler scheduler, UnitOfWork work, IdGenerator ids,
			DeletedFiles files, OutputCredits credits) {
		return new PageRequests(store, catalog, scheduler, work, ids, files, credits);
	}

	@Bean
	MakePage makePage(PageStore store, ProductSheets catalog, PageWriterAi ai, PageImages images, AiUsageStore usage, BlogPhotos photos) {
		return new MakePage(store, catalog, ai, images, usage, photos);
	}

	@Bean
	EditPage editPage(PageStore store, ProductSheets catalog, PageImages images, BlogPhotos photos) {
		return new EditPage(store, catalog, images, photos);
	}

	@Bean
	ReviewText reviewText(ProductSheets catalog, PageWriterAi ai, AiUsageStore usage) {
		return new ReviewText(catalog, ai, usage);
	}

	@Bean
	PageQueries pageQueries(PageStore store, ProductSheets catalog) {
		return new PageQueries(store, catalog);
	}
}
