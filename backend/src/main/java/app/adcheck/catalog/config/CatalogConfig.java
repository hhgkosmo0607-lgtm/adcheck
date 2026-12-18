package app.adcheck.catalog.config;

import org.springframework.context.annotation.Bean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;

import app.adcheck.shared.application.port.AiUsageStore;
import app.adcheck.shared.application.port.DeletedFiles;
import app.adcheck.shared.application.port.IdGenerator;
import app.adcheck.shared.application.port.JobScheduler;
import app.adcheck.shared.application.port.UnitOfWork;
import app.adcheck.ad.application.port.CatalogReader;
import app.adcheck.catalog.application.*;
import app.adcheck.catalog.application.api.BrandDirectory;
import app.adcheck.catalog.application.api.ProductSheets;
import app.adcheck.catalog.application.port.*;

/** 카탈로그 유스케이스와 바깥 연결을 조립한다. */
@Configuration
public class CatalogConfig {
	@Bean DeleteBrand deleteBrand(BrandDataEraser data, DeletedFiles files) { return new DeleteBrand(data, files); }
	@Bean BrandService brandService(BrandStore brands, ProductStore products) { return new BrandService(brands, products); }
	@Bean CatalogForAds catalogForAds(BrandService service, ProductStore products, BrandStore brands, AdMaterialFinder materials, PhotoAnalysis analysis) { return new CatalogForAds(service, products, brands, materials, analysis); }
    @Bean AdMaterialFinder adMaterialFinder(PhotoReader photos, SalesPageReader pages, FactSuggesterAi ai, AiUsageStore usage) { return new AdMaterialFinder(photos, pages, ai, usage); }
	@Bean ProductSheets productSheets(CatalogForAds catalog) { return new CatalogForPages(catalog); }
	@Bean BrandDirectory brandDirectory(BrandStore brands) { return (user, id) -> brands.find(user, id).isPresent(); }
	@Bean(destroyMethod = "close") PhotoAnalysis photoAnalysis(PhotoAnalysisStore pending, BrandStore brands, PhotoFiles files, PhotoKindFinder kinds,
			@Value("${adcheck.photo-analysis.concurrency:2}") int concurrency) {
		return new PhotoAnalysis(pending, brands, files, kinds, concurrency);
	}
	@Bean PhotoKindFinder photoKindFinder(PhotoKindAi ai, AiUsageStore usage) { return new PhotoKindFinder(ai, usage); }
	@Bean PhotoFocusFiller photoFocusFiller(PhotoAnalysis analysis, BrandStore brands) { return new PhotoFocusFiller(analysis, brands); }
	@Bean PhotoImporter photoImporter(ProductStore products, BrandStore brands, PhotoFiles files, SalesPageReader page, ImageInspector images, PhotoKindFinder kinds) { return new PhotoImporter(products, brands, files, page, images, kinds); }
	@Bean FactFinder factFinder(ProductStore products, CatalogReader catalog, PhotoReader photos, SalesPageReader page, FactSuggesterAi ai, AiUsageStore usage) { return new FactFinder(products, catalog, photos, page, ai, usage); }
    @Bean SpecFinder specFinder(ProductStore products, SalesPageReader page, SpecSuggesterAi ai, AiUsageStore usage) { return new SpecFinder(products, page, ai, usage); }
	@Bean ReviewFinder reviewFinder(ProductStore products, SalesPageReader page, ReviewSuggesterAi ai, AiUsageStore usage) { return new ReviewFinder(products, page, ai, usage); }
	@Bean ManageBrands manageBrands(BrandStore brands, PhotoFiles files, ImageInspector images) { return new ManageBrands(brands, files, images); }
	@Bean ManageProducts manageProducts(ProductStore products, BrandStore brands, PhotoFiles files) { return new ManageProducts(products, brands, files); }
	@Bean ManageProductFacts manageProductFacts(ProductStore products, FactFinder facts) { return new ManageProductFacts(products, facts); }
	@Bean ReviseFacts reviseFacts(ProductStore products, UnitOfWork work) { return new ReviseFacts(products, work); }
	@Bean ManageDocuments manageDocuments(BrandStore brands, ProductStore products, DocumentStore documents, DocumentFiles files, JobScheduler scheduler, UnitOfWork work, IdGenerator ids) { return new ManageDocuments(brands, products, documents, files, scheduler, work, ids); }
	@Bean ReadDocument readDocument(DocumentStore documents, BrandStore brands, ProductStore products, DocumentFiles files, DocumentReader reader, DocumentFactAi ai, ImageTextAi images, AiUsageStore usage, UnitOfWork work) { return new ReadDocument(documents, brands, products, files, reader, ai, images, usage, work); }
	@Bean ManageProductPhotos manageProductPhotos(ProductStore products, BrandStore brands, PhotoFiles files, PhotoImporter importer, ImageInspector images) { return new ManageProductPhotos(products, brands, files, importer, images); }
}
