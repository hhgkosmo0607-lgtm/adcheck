package app.briefly.page.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import app.briefly.ad.application.port.CatalogReader;
import app.briefly.page.adapter.out.render.DetailRenderer;
import app.briefly.page.application.EditPage;
import app.briefly.page.application.MakePage;
import app.briefly.page.application.PageImages;
import app.briefly.page.application.PageQueries;
import app.briefly.page.application.PageRequests;
import app.briefly.page.application.ReviewText;
import app.briefly.page.application.port.PageFiles;
import app.briefly.page.application.port.PagePainter;
import app.briefly.page.application.port.PageStore;
import app.briefly.page.application.port.PageWriterAi;
import app.briefly.shared.application.port.AiUsageStore;
import app.briefly.shared.application.port.DeletedFiles;
import app.briefly.shared.application.port.IdGenerator;
import app.briefly.shared.application.port.JobScheduler;
import app.briefly.shared.application.port.UnitOfWork;

/** 블로그 글·상세페이지 요청·제작·고치기·조회의 조립. */
@Configuration
public class PageConfig {

	@Bean
	DetailRenderer pagePainter() {
		return new DetailRenderer();
	}

	@Bean
	PageImages pageImages(PagePainter painter, PageFiles files) {
		return new PageImages(painter, files);
	}

	@Bean
	PageRequests pageRequests(PageStore store, CatalogReader catalog, JobScheduler scheduler, UnitOfWork work, IdGenerator ids,
			DeletedFiles files) {
		return new PageRequests(store, catalog, scheduler, work, ids, files);
	}

	@Bean
	MakePage makePage(PageStore store, CatalogReader catalog, PageWriterAi ai, PageImages images, AiUsageStore usage) {
		return new MakePage(store, catalog, ai, images, usage);
	}

	@Bean
	EditPage editPage(PageStore store, CatalogReader catalog, PageImages images) {
		return new EditPage(store, catalog, images);
	}

	@Bean
	ReviewText reviewText(CatalogReader catalog, PageWriterAi ai, AiUsageStore usage) {
		return new ReviewText(catalog, ai, usage);
	}

	@Bean
	PageQueries pageQueries(PageStore store, CatalogReader catalog) {
		return new PageQueries(store, catalog);
	}
}
