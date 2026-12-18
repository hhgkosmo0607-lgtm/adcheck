package app.adcheck.ad.application.request;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

import app.adcheck.ad.application.port.AdRequestStore;
import app.adcheck.ad.application.port.BriefReaderAi;
import app.adcheck.ad.application.port.CatalogReader;
import app.adcheck.ad.application.port.CatalogWriter;
import app.adcheck.ad.domain.AdRequest;
import app.adcheck.ad.domain.AdSubject;
import app.adcheck.ad.domain.BriefDraft;
import app.adcheck.ad.domain.Genre;
import app.adcheck.ad.domain.TemplateType;
import app.adcheck.ad.domain.brief.BriefExtraction;
import app.adcheck.ad.domain.context.AdContext;
import app.adcheck.ad.domain.context.AdFact;
import app.adcheck.ad.domain.look.CreativeChoice;
import app.adcheck.ad.domain.look.Look;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.application.port.AiUsageStore;
import app.adcheck.shared.domain.error.BadRequestException;
import app.adcheck.shared.domain.error.ConflictException;
import app.adcheck.support.Samples;

/** 거절된 브리프가 카탈로그 기본값을 바꾸지 않는지 확인한다. */
class CreateAdTest {
	private final UserId user = new UserId(UUID.randomUUID());
	private final AdContext ctx = Samples.ctx();
	private final AdRequestStore requests = mock(AdRequestStore.class);
	private final CatalogReader catalog = mock(CatalogReader.class);
	private final CatalogWriter writer = mock(CatalogWriter.class);
	private final BriefReaderAi normalizer = mock(BriefReaderAi.class);
	private final SubmitAd submission = mock(SubmitAd.class);
	private final CreateAd create = new CreateAd(requests, catalog, writer, normalizer, submission, () -> 0L, mock(AiUsageStore.class));

	private void product() {
		when(catalog.findProduct(user, Samples.PRODUCT_ID)).thenReturn(Optional.of(ctx.product()));
		when(catalog.context(user, Samples.PRODUCT_ID)).thenReturn(ctx);
		when(catalog.findBrand(user, Samples.BRAND_ID)).thenReturn(Optional.of(ctx.brand()));
	}

	private CreateAd.NewAd input(Integer count, String key, Look look, String target, String text) {
		return new CreateAd.NewAd(Samples.PRODUCT_ID, text, null, TemplateType.PRODUCT_INTRO, key, target,
				"  말투  ", look, Genre.GOODS, count);
	}

	@ParameterizedTest
	@org.junit.jupiter.params.provider.NullSource
	@ValueSource(ints = {4})
	void mixedUsesAutoOrSelectedCountAndComputesLayout(Integer count) {
		product();
		create.create(user, new CreateAd.NewAd(Samples.PRODUCT_ID, "", null, TemplateType.MIXED,
				"fact_01", null, null, Look.NONE, Genre.GOODS, count));
		var draft = ArgumentCaptor.forClass(BriefDraft.class);
		verify(requests).insert(eq(user), eq(""), draft.capture(), eq(AdRequest.Phase.NEEDS_INPUT));
		assertThat(draft.getValue().cardCount()).isEqualTo(count == null ? 5 : count);
		assertThat(draft.getValue().mixedLayout().features()).isEqualTo(3);
		assertThat(draft.getValue().notes()).isEmpty();
	}

	@ParameterizedTest
	@ValueSource(ints = {0, 2, 6, 11})
	void mixedRejectsCountOutsideMaterialRange(int count) {
		product();
		assertThatThrownBy(() -> create.create(user, new CreateAd.NewAd(Samples.PRODUCT_ID, "", null, TemplateType.MIXED,
				"fact_01", null, null, Look.NONE, Genre.GOODS, count)))
				.isInstanceOf(app.adcheck.shared.domain.error.BadRequestException.class).hasMessageContaining("3~5장");
		verifyNoInteractions(requests);
	}

	@Test
	void chosenFactsAreSavedOnTheBriefAndUnknownOnesAreRefused() {
		product();
		String first = ctx.facts().get(0).code();
		create.create(user, new CreateAd.NewAd(Samples.PRODUCT_ID, "", null, TemplateType.PRODUCT_INTRO, first, null, null, Look.NONE,
				Genre.GOODS, 4, null, null, List.of(first)));
		var draft = ArgumentCaptor.forClass(BriefDraft.class);
		verify(requests).insert(eq(user), eq(""), draft.capture(), eq(AdRequest.Phase.NEEDS_INPUT));
		assertThat(draft.getValue().factCodes()).containsExactly(first);
		// 고른 사실만 남긴 문맥
		assertThat(ctx.onlyFacts(List.of(first)).facts()).extracting(AdFact::code).containsExactly(first);
		assertThat(ctx.onlyFacts(List.of()).facts()).hasSameSizeAs(ctx.facts());

		assertThatThrownBy(() -> create.create(user, new CreateAd.NewAd(Samples.PRODUCT_ID, "", null, TemplateType.PRODUCT_INTRO, null, null,
				null, Look.NONE, Genre.GOODS, 4, null, null, List.of("fact_99")))).isInstanceOf(BadRequestException.class)
				.hasMessageContaining("확정되지 않았거나 없는");
	}

	@Test
	void rejectedFactDoesNotWriteTargetLookOrGenre() {
		product();
		assertThatThrownBy(() -> create.create(user, input(4, "missing", Look.NONE, "새 대상", "")))
				.hasMessage("강조할 장점을 다시 골라주세요");
		verifyNoInteractions(writer, requests, normalizer, submission);
	}

	@Test
	void rejectedPhotosDoNotWriteTargetLookOrGenre() {
		product();
		var choice = new CreativeChoice(CreativeChoice.VERSION, CreativeChoice.Direction.LIFESTYLE,
				Set.of(CreativeChoice.Preference.BIG_PHOTO), CreativeChoice.Layout.PHOTO_FIRST);
		var look = new Look(null, null, null, null, null, null, null, choice);
		assertThatThrownBy(() -> create.create(user, input(4, null, look, "새 대상", "")))
				.hasMessage("고른 광고 예시를 만들려면 제품 사진을 올려주세요");
		verifyNoInteractions(writer, requests, normalizer, submission);
	}

	@Test
	void rejectedTopicDoesNotRememberLookOrTouchProducts() {
		var subject = new AdSubject(AdSubject.Mode.TOPIC, "정리하는 법", "정리 자료", List.of(), List.of());
		when(catalog.context(user, Samples.BRAND_ID, null, subject))
				.thenReturn(new AdContext(ctx.brand(), null, List.of(), List.of()));
		var in = new CreateAd.NewAd(null, "", null, null, null, "새 대상", "말투", Look.NONE,
				null, 0, Samples.BRAND_ID, subject);
		assertThatThrownBy(() -> create.create(user, in)).isInstanceOf(BadRequestException.class);
		verifyNoInteractions(writer, requests, normalizer, submission);
	}

	@Test
	void successfulTopicRemembersUnresolvedToneAndKeepsWriteOrder() {
		var subject = new AdSubject(AdSubject.Mode.TOPIC, "정리하는 법", "정리 자료", List.of(), List.of());
		var context = new AdContext(ctx.brand(), null,
				List.of(new AdFact(UUID.randomUUID(), "topic_01", "정리하는 법", "정리 자료")), List.of());
		when(catalog.context(user, Samples.BRAND_ID, null, subject)).thenReturn(context);
		UUID id = UUID.randomUUID();
		when(requests.insert(eq(user), eq("추가 요청"), any(), eq(AdRequest.Phase.NEEDS_INPUT))).thenReturn(id);
		var in = new CreateAd.NewAd(null, "  추가 요청  ", null, null, null, null, null, null,
				null, 4, Samples.BRAND_ID, subject);
		assertThat(create.create(user, in)).isEqualTo(id);
		var draft = ArgumentCaptor.forClass(BriefDraft.class);
		var order = inOrder(requests, writer, submission);
		order.verify(requests).insert(eq(user), eq("추가 요청"), draft.capture(), eq(AdRequest.Phase.NEEDS_INPUT));
		order.verify(writer).rememberLook(user, Samples.BRAND_ID, null, Look.NONE);
		order.verify(writer).touchBrand(user, Samples.BRAND_ID);
		order.verify(submission).submitIfComplete(user, id, draft.getValue());
		order.verifyNoMoreInteractions();
		assertThat(draft.getValue().tone()).isEqualTo(ctx.brand().tone().personality());
		assertThat(draft.getValue().notes()).containsExactly("추가 요청");
		verifyNoInteractions(normalizer);
	}

	@ParameterizedTest
	@org.junit.jupiter.params.provider.EnumSource(value = TemplateType.class, names = {"PRODUCT_INTRO", "MIXED"})
	void successfulProductKeepsContextAndCatalogValuesAndOrder(TemplateType template) {
		product();
		UUID id = UUID.randomUUID();
		when(requests.insert(eq(user), eq("추가 요청"), any(), eq(AdRequest.Phase.NEEDS_INPUT))).thenReturn(id);
		when(normalizer.extract(eq("추가 요청"), any())).thenReturn(new BriefReaderAi.Read(BriefExtraction.none(), List.of(), true));
		UUID hold = UUID.randomUUID();
		when(submission.hold(user)).thenReturn(hold);
		assertThat(create.create(user, new CreateAd.NewAd(Samples.PRODUCT_ID, "  추가 요청  ", null, template, null, "  새 대상  ", "  말투  ", Look.NONE, Genre.GOODS, template.mixed() ? null : 4))).isEqualTo(id);
		var context = ArgumentCaptor.forClass(AdContext.class);
		var draft = ArgumentCaptor.forClass(BriefDraft.class);
		var order = inOrder(normalizer, writer, requests, submission);
		// AI를 부르기 전에 크레딧을 잡아 두고, 그것으로 등록한 뒤 놓는다 (이미 썼으면 놓기는 아무것도 하지 않는다)
		order.verify(submission).hold(user);
		order.verify(normalizer).extract(eq("추가 요청"), context.capture());
		order.verify(writer).setTarget(user, Samples.PRODUCT_ID, "새 대상");
		order.verify(writer).rememberLook(user, Samples.BRAND_ID, "말투", Look.NONE);
		order.verify(writer).setGenre(user, Samples.PRODUCT_ID, "GOODS");
		order.verify(requests).insert(eq(user), eq("추가 요청"), draft.capture(), eq(AdRequest.Phase.NEEDS_INPUT));
		order.verify(writer).touch(user, Samples.PRODUCT_ID);
		order.verify(writer).touchBrand(user, Samples.BRAND_ID);
		order.verify(submission).submitIfComplete(user, id, draft.getValue(), hold);
		order.verify(submission).release(user, hold);
		order.verifyNoMoreInteractions();
		assertThat(context.getValue().product()).isEqualTo(ctx.product().withTarget("새 대상"));
		assertThat(context.getValue().products()).containsExactly(ctx.product().withTarget("새 대상"));
		assertThat(context.getValue().target()).isEqualTo("새 대상");
		assertThat(ctx.product().target()).isNull();
		assertThat(draft.getValue().target()).isEqualTo("새 대상");
		assertThat(draft.getValue().tone()).isEqualTo("말투");
		assertThat(draft.getValue().cardCount()).isEqualTo(template.mixed() ? 5 : 4);
		assertThat(draft.getValue().genre()).isEqualTo(Genre.GOODS);
	}

	@Test
	void blankTargetKeepsOriginalContextButUsesAnyoneWithoutOverwritingProduct() {
		product();
		when(normalizer.extract(eq("추가 요청"), any())).thenReturn(new BriefReaderAi.Read(BriefExtraction.none(), List.of(), true));
		create.create(user, input(4, null, Look.NONE, "  ", "추가 요청"));
		verify(normalizer).extract("추가 요청", ctx);
		var draft = ArgumentCaptor.forClass(BriefDraft.class);
		verify(requests).insert(eq(user), eq("추가 요청"), draft.capture(), eq(AdRequest.Phase.NEEDS_INPUT));
		assertThat(draft.getValue().target()).isEqualTo("특정 대상 없음 — 이 제품을 살 만한 누구나");
		var order = inOrder(writer);
		order.verify(writer).rememberLook(user, Samples.BRAND_ID, "말투", Look.NONE);
		order.verify(writer).setGenre(user, Samples.PRODUCT_ID, "GOODS");
		order.verify(writer).touch(user, Samples.PRODUCT_ID);
		order.verify(writer).touchBrand(user, Samples.BRAND_ID);
		order.verifyNoMoreInteractions();
	}

	/** 남은 횟수·하루 한도가 없으면 요청 문장을 AI로 읽기 전에 거절하고 아무것도 저장하지 않는다 */
	@Test
	void noCreditLeftRefusesBeforeAiAndWritesNothing() {
		product();
		doThrow(new ConflictException("다 썼어요")).when(submission).hold(user);
		assertThatThrownBy(() -> create.create(user, input(4, null, Look.NONE, "새 대상", "추가 요청")))
				.isInstanceOf(ConflictException.class).hasMessage("다 썼어요");
		verifyNoInteractions(normalizer, writer, requests);
	}

	/** 문장이 없어도 바로 제작에 들어갈 요청이면 저장 전에 거절한다 */
	@Test
	void noCreditLeftRefusesCompleteRequestBeforeSaving() {
		product();
		doThrow(new ConflictException("다 썼어요")).when(submission).checkAvailable(user);
		assertThatThrownBy(() -> create.create(user, new CreateAd.NewAd(Samples.PRODUCT_ID, "", app.adcheck.ad.domain.Goal.PURCHASE,
				TemplateType.PRODUCT_INTRO, "fact_01", "새 대상", null, Look.NONE, Genre.GOODS, 4)))
				.isInstanceOf(ConflictException.class);
		verifyNoInteractions(normalizer, writer, requests);
	}

	/** 여러 제품·주제 광고도 저장 전에 거절한다 */
	@Test
	void noCreditLeftRefusesCompleteTopicBeforeSaving() {
		var subject = new AdSubject(AdSubject.Mode.TOPIC, "정리하는 법", "정리 자료", List.of(), List.of());
		var context = new AdContext(ctx.brand(), null,
				List.of(new AdFact(UUID.randomUUID(), "topic_01", "정리하는 법", "정리 자료")), List.of());
		when(catalog.context(user, Samples.BRAND_ID, null, subject)).thenReturn(context);
		doThrow(new ConflictException("다 썼어요")).when(submission).checkAvailable(user);
		var in = new CreateAd.NewAd(null, "", app.adcheck.ad.domain.Goal.PURCHASE, null, null, null, null, null,
				null, 4, Samples.BRAND_ID, subject);
		assertThatThrownBy(() -> create.create(user, in)).isInstanceOf(ConflictException.class);
		verifyNoInteractions(normalizer, writer, requests);
	}
}
