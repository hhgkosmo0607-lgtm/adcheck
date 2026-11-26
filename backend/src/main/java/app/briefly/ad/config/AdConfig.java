package app.briefly.ad.config;

import app.briefly.ad.adapter.out.ai.BriefNormalizer;
import app.briefly.ad.adapter.out.ai.CardDesigner;
import app.briefly.ad.adapter.out.ai.PromptAssembler;
import app.briefly.ad.adapter.out.ai.PromptCopyAi;
import app.briefly.ad.adapter.out.ai.PromptPhotoPicker;
import app.briefly.ad.adapter.out.photo.StoredPhotoSource;
import app.briefly.ad.adapter.out.render.CardRenderer;
import app.briefly.ad.application.content.ConfirmKnowledge;
import app.briefly.ad.application.content.ContentVersions;
import app.briefly.ad.application.content.EditCopy;
import app.briefly.ad.application.content.PhotoChoices;
import app.briefly.ad.application.content.RestoreVersion;
import app.briefly.ad.application.content.RewriteCard;
import app.briefly.ad.application.content.SwapPhoto;
import app.briefly.ad.application.generate.GenerateAd;
import app.briefly.ad.application.paint.CardMaker;
import app.briefly.ad.application.photo.CardImages;
import app.briefly.ad.application.photo.PhotoPlanner;
import app.briefly.ad.application.port.AdNotifier;
import app.briefly.ad.application.port.AdRequestStore;
import app.briefly.ad.application.port.AfterGenerate;
import app.briefly.ad.application.port.PhotoFocusFinder;
import app.briefly.ad.application.port.RequestDataEraser;
import app.briefly.ad.application.port.BriefReaderAi;
import app.briefly.ad.application.port.CardPainter;
import app.briefly.ad.application.port.CatalogReader;
import app.briefly.ad.application.port.CatalogWriter;
import app.briefly.ad.application.port.ContentFiles;
import app.briefly.ad.application.port.ContentStore;
import app.briefly.ad.application.port.CopyAi;
import app.briefly.ad.application.port.DesignerAi;
import app.briefly.ad.application.port.PhotoPickerAi;
import app.briefly.ad.application.port.PhotoSource;
import app.briefly.ad.application.port.PostStatusReader;
import app.briefly.ad.application.query.AdQueries;
import app.briefly.ad.application.query.PublishableAdsQuery;
import app.briefly.ad.application.request.DeleteRequest;
import app.briefly.ad.application.request.AnswerQuestions;
import app.briefly.ad.application.request.CreateAd;
import app.briefly.ad.application.request.Regenerate;
import app.briefly.ad.application.request.SubmitAd;
import app.briefly.ad.application.write.CopyEngine;
import app.briefly.platform.ai.LlmClient;
import app.briefly.platform.config.BrieflyProperties;
import app.briefly.platform.storage.FileStorage;
import app.briefly.shared.application.port.AiUsageStore;
import app.briefly.shared.application.port.Clock;
import app.briefly.shared.application.port.IdGenerator;
import app.briefly.shared.application.port.DeletedFiles;
import app.briefly.shared.application.port.JobReader;
import app.briefly.shared.application.port.JobScheduler;
import app.briefly.shared.application.port.UnitOfWork;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

/** 광고 요청·제작·결과물 편집·조회와 외부 연결의 조립. */
@Configuration
public class AdConfig {
	@Bean
	PromptAssembler promptAssembler(@Value("${briefly.prompts.version:v2}") String version) {
		return new PromptAssembler(version);
	}

	@Bean
	PromptCopyAi copyAi(LlmClient llm, PromptAssembler prompts, JsonMapper mapper) {
		return new PromptCopyAi(llm, prompts, mapper);
	}

	@Bean
	BriefNormalizer briefReaderAi(LlmClient llm, PromptAssembler prompts, JsonMapper mapper) {
		return new BriefNormalizer(llm, prompts, mapper);
	}

	@Bean
	CardDesigner designerAi(LlmClient llm, PromptAssembler prompts, JsonMapper mapper) {
		return new CardDesigner(llm, prompts, mapper);
	}

	@Bean
	PromptPhotoPicker photoPickerAi(LlmClient llm, PromptAssembler prompts, JsonMapper mapper) {
		return new PromptPhotoPicker(llm, prompts, mapper);
	}

	@Bean
	CopyEngine copyEngine(CopyAi ai, BrieflyProperties props) {
		return new CopyEngine(ai, props.limits().maxRetries());
	}

	@Bean
	PhotoPlanner photoPlanner(PhotoPickerAi ai) {
		return new PhotoPlanner(ai);
	}

	@Bean
	StoredPhotoSource photoSource(FileStorage storage) {
		return new StoredPhotoSource(storage);
	}

	@Bean
	CardImages cardImages(PhotoSource source, @Value("${briefly.cutout.enabled:false}") boolean cutout, PhotoFocusFinder focus) {
		return new CardImages(source, cutout, focus);
	}

	@Bean
	CardRenderer cardPainter() {
		return new CardRenderer();
	}

	@Bean
	CardMaker cardMaker(CardPainter painter, DesignerAi ai, @Value("${briefly.design.ai:true}") boolean enabled) {
		return new CardMaker(painter, ai, enabled);
	}

	@Bean
	DeleteRequest deleteRequest(RequestDataEraser data, DeletedFiles files) {
		return new DeleteRequest(data, files);
	}

	@Bean
	SubmitAd submitAd(AdRequestStore requests, JobReader jobs, JobScheduler scheduler, BrieflyProperties props, UnitOfWork work) {
		return new SubmitAd(requests, jobs, scheduler, props.limits().dailyGenerations(), work);
	}

	@Bean
	CreateAd createAd(AdRequestStore requests, CatalogReader catalog, CatalogWriter writer, BriefReaderAi ai, SubmitAd submit, Clock clock, AiUsageStore usage) {
		return new CreateAd(requests, catalog, writer, ai, submit, clock, usage);
	}

	@Bean
	AnswerQuestions answerQuestions(AdRequestStore requests, CatalogReader catalog, CatalogWriter writer, SubmitAd submit) {
		return new AnswerQuestions(requests, catalog, writer, submit);
	}

	@Bean
	Regenerate regenerate(AdRequestStore requests, SubmitAd submit) {
		return new Regenerate(requests, submit);
	}

	@Bean
	ContentVersions contentVersions(ContentStore contents, AdRequestStore requests, CatalogReader catalog,
			CardMaker maker, CardImages images, ContentFiles files, Clock clock, IdGenerator ids, UnitOfWork work, AiUsageStore usage) {
		return new ContentVersions(contents, requests, catalog, maker, images, files, clock, ids, work, usage);
	}

	@Bean
	EditCopy editCopy(ContentVersions versions, CopyEngine engine) {
		return new EditCopy(versions, engine);
	}

	@Bean
	RewriteCard rewriteCard(ContentVersions versions, CopyEngine engine) {
		return new RewriteCard(versions, engine);
	}

	@Bean
	SwapPhoto swapPhoto(ContentVersions versions, ContentStore contents) {
		return new SwapPhoto(versions, contents);
	}

	@Bean
	RestoreVersion restoreVersion(ContentVersions versions, ContentStore contents, IdGenerator ids, UnitOfWork work) {
		return new RestoreVersion(versions, contents, ids, work);
	}

	@Bean
	PhotoChoices photoChoices(ContentVersions versions) {
		return new PhotoChoices(versions);
	}

	@Bean
	ConfirmKnowledge confirmKnowledge(ContentStore contents) {
		return new ConfirmKnowledge(contents);
	}

	@Bean
	AdQueries adQueries(AdRequestStore requests, ContentStore contents, JobReader jobs, CatalogReader catalog,
			PostStatusReader posts) {
		return new AdQueries(requests, contents, jobs, catalog, posts);
	}

	@Bean
	PublishableAdsQuery publishableAdsQuery(ContentStore contents, AdRequestStore requests) {
		return new PublishableAdsQuery(contents, requests);
	}

	@Bean
	GenerateAd generateAd(AdRequestStore requests, ContentStore contents, CatalogReader catalog, CopyEngine engine,
			CardMaker maker, ContentFiles files, PhotoPlanner planner, CardImages images, AfterGenerate after,
			AdNotifier notifier, Clock clock, IdGenerator ids, UnitOfWork work, AiUsageStore usage) {
		return new GenerateAd(requests, contents, catalog, engine, maker, files, planner, images, after, notifier, clock, ids, work, usage);
	}
}
