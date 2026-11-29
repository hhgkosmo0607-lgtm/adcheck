package app.adcheck.ad.application.content;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.AdditionalAnswers.delegatesTo;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

import app.adcheck.ad.application.api.PublishableAds;
import app.adcheck.ad.application.paint.CardMaker;
import app.adcheck.ad.application.photo.CardImages;
import app.adcheck.ad.application.port.AdRequestStore;
import app.adcheck.ad.application.port.ContentFiles;
import app.adcheck.ad.application.port.ContentStore;
import app.adcheck.ad.application.request.Regenerate;
import app.adcheck.ad.application.request.SubmitAd;
import app.adcheck.ad.domain.AdRequest;
import app.adcheck.ad.domain.Content;
import app.adcheck.ad.domain.TemplateType;
import app.adcheck.ad.domain.write.ReviewRound;
import app.adcheck.publishing.application.PublishService;
import app.adcheck.publishing.application.port.IgAccountStore;
import app.adcheck.publishing.application.port.PostStore;
import app.adcheck.publishing.domain.IgAccount;
import app.adcheck.shared.application.port.AiUsageStore;
import app.adcheck.shared.application.port.JobReader;
import app.adcheck.shared.application.port.JobScheduler;
import app.adcheck.shared.application.port.OutputCredits;
import app.adcheck.shared.application.port.UnitOfWork;
import app.adcheck.shared.domain.JobKind;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.error.ConflictException;
import app.adcheck.support.IntegrationTest;
import app.adcheck.support.Samples;

/** 내장 DB로 동시 등록과 저장 실패를 확인한다. */
@IntegrationTest
class ConsistencyTest {
	@Autowired JdbcClient jdbc;
	@Autowired UnitOfWork work;
	@Autowired ContentStore contents;
	@Autowired PostStore posts;
	@Autowired JobReader jobs;
	@Autowired JobScheduler scheduler;
	@Autowired OutputCredits credits;
	UserId user;
	UUID requestId;

	@BeforeEach
	void prepare() {
		user = new UserId(UUID.randomUUID());
		jdbc.sql("insert into users (id, email) values (:id, 'consistency@test')").param("id", user.value()).update();
		requestId = request();
	}

	@Test
	void concurrentSubmissionsRespectDailyLimit() throws Exception {
		var regenerate = regenerate(1);
		UUID other = request();
		assertThat(together(() -> attempt(() -> regenerate.regenerate(user, requestId)),
				() -> attempt(() -> regenerate.regenerate(user, other))))
				.containsExactlyInAnyOrder("성공", "오늘 만들 수 있는 횟수(1번)를 모두 썼습니다. 내일 다시 시도해주세요");
		assertThat(jobs.countToday(user, JobKind.GENERATE)).isEqualTo(1);
	}

	@Test
	void concurrentSubmissionsSpendOnlyTheCreditLeft() throws Exception {
		var regenerate = regenerate(10);
		UUID other = request();
		// 이번 달 크레딧이 1개만 남았다 (테스트 설정의 무료 한도 1000)
		jdbc.sql("insert into credit_months (user_id, month, used) values (:u, :m, 999)").param("u", user.value())
				.param("m", YearMonth.now(ZoneId.of("Asia/Seoul")).atDay(1)).update();
		assertThat(together(() -> attempt(() -> regenerate.regenerate(user, requestId)),
				() -> attempt(() -> regenerate.regenerate(user, other))))
				.containsExactlyInAnyOrder("성공", "이번 달 만들 수 있는 횟수(1000번)를 모두 썼어요. 다음 달 1일에 다시 채워져요");
		assertThat(jobs.countToday(user, JobKind.GENERATE)).isEqualTo(1);
		assertThat(jdbc.sql("select count(*) from credit_spends where user_id = :u").param("u", user.value())
				.query(Integer.class).single()).isEqualTo(1);
	}

	@Test
	void concurrentRegenerationRegistersOnlyOneJob() throws Exception {
		var regenerate = regenerate(10);
		assertThat(together(() -> attempt(() -> regenerate.regenerate(user, requestId)),
				() -> attempt(() -> regenerate.regenerate(user, requestId))))
				.containsExactlyInAnyOrder("성공", "이미 만들고 있습니다");
		assertThat(jobs.countToday(user, JobKind.GENERATE)).isEqualTo(1);
	}

	@Test
	void databaseAlsoRejectsActiveDuplicateAndAllowsAfterCompletion() {
		UUID first = scheduler.enqueue(user, requestId, JobKind.GENERATE, null);
		assertThatThrownBy(() -> scheduler.enqueue(user, requestId, JobKind.GENERATE, null))
				.isInstanceOf(ConflictException.class).hasMessage("이미 만들고 있습니다");
		jdbc.sql("update jobs set status = 'DONE' where id = :id").param("id", first).update();
		assertThat(scheduler.enqueue(user, requestId, JobKind.GENERATE, null)).isNotNull();
	}

	@Test
	void concurrentEditsSaveDifferentVersions() throws Exception {
		Content prev = previous();
		var versions = versions(contents);
		List<Saved> saved = together(() -> save(versions, prev), () -> save(versions, prev));
		assertThat(saved).extracting(Saved::version).containsExactlyInAnyOrder(2, 3);
		assertThat(contents.versions(user, requestId)).hasSize(3);
		for (Saved result : saved) assertThat(contents.reviews(user, result.contentId())).hasSize(1);
	}

	@Test
	void reviewFailureRollsBackContent() {
		Content prev = previous();
		// 프록시를 스파이로 감싸지 않고, 일반 호출만 실제 저장소에 넘긴다.
		ContentStore failing = mock(ContentStore.class, delegatesTo(contents));
		doThrow(new IllegalStateException("검수 저장 실패")).when(failing).insertReview(any(), any(), any());
		assertThatThrownBy(() -> save(versions(failing), prev)).hasMessage("검수 저장 실패");
		assertThat(contents.versions(user, requestId)).hasSize(1);
		assertThat(save(versions(contents), prev).version()).isEqualTo(2);
	}

	@Test
	void enqueueFailureRollsBackPostAndAllowsRetry() {
		Content content = previous();
		PublishableAds ads = mock(PublishableAds.class);
		IgAccountStore accounts = mock(IgAccountStore.class);
		IgAccount account = mock(IgAccount.class);
		AdRequest request = new AdRequest(requestId, null, null, "", null, AdRequest.Phase.SUBMITTED, null);
		when(ads.find(user, content.id())).thenReturn(Optional.of(content));
		when(ads.request(user, requestId)).thenReturn(Optional.of(request));
		when(accounts.forBrand(user, null)).thenReturn(Optional.of(account));
		// 계정 외래키는 nullable이다. 실제 인스타 호출 없이 DB 저장만 검사한다.
		UUID accountId = UUID.randomUUID();
		when(account.id()).thenReturn(accountId);
		when(account.canPublish(org.mockito.ArgumentMatchers.any(java.time.OffsetDateTime.class))).thenReturn(true);
		PostStore nullableAccount = mock(PostStore.class, delegatesTo(posts));
		doAnswer(inv -> posts.create(inv.getArgument(0), inv.getArgument(1), null))
				.when(nullableAccount).create(any(), any(), any());
		JobScheduler failing = (u, r, k, p) -> {
			scheduler.enqueue(u, r, k, p);
			throw new IllegalStateException("작업 등록 실패");
		};
		var service = new PublishService(ads, accounts, nullableAccount, failing, work);
		assertThatThrownBy(() -> service.publish(user, content.id(), accountId)).hasMessage("작업 등록 실패");
		assertThat(posts.forContent(user, content.id())).isEmpty();
		assertThat(jobs.countToday(user, JobKind.PUBLISH)).isZero();
		assertThat(new PublishService(ads, accounts, nullableAccount, scheduler, work)
				.publish(user, content.id(), accountId)).isNotNull();
	}

	private Regenerate regenerate(int limit) {
		AdRequestStore requests = mock(AdRequestStore.class);
		when(requests.find(eq(user), any())).thenAnswer(inv -> Optional.of(
				new AdRequest(inv.getArgument(1), null, null, "", null, AdRequest.Phase.SUBMITTED, null)));
		return new Regenerate(requests, new SubmitAd(requests, jobs, scheduler, limit, work, credits));
	}

	private UUID request() {
		return jdbc.sql("insert into requests (user_id, raw_text, status) values (:u, '', 'SUBMITTED') returning id")
				.param("u", user.value()).query(UUID.class).single();
	}

	private Content previous() {
		UUID id = UUID.randomUUID();
		contents.insert(user, id, requestId, 1, null, Samples.productIntro(), List.of("card-01.jpg", "card-02.jpg"), List.of(), 0, null, null, List.of());
		return contents.find(user, id).orElseThrow();
	}

	private ContentVersions versions(ContentStore store) {
		var maker = mock(CardMaker.class);
		when(maker.make(any(), any(), any(), any(), any())).thenReturn(new CardMaker.Made(List.of(new byte[] {1}), null));
		return new ContentVersions(store, null, null, maker,
				new CardImages(null, false), mock(ContentFiles.class), System::currentTimeMillis, UUID::randomUUID, work, mock(AiUsageStore.class));
	}

	private Saved save(ContentVersions versions, Content prev) {
		return versions.save(user, prev, new ContentVersions.Source(Samples.brief(TemplateType.PRODUCT_INTRO), Samples.ctx()),
				Samples.productIntro(), List.of(new ReviewRound(1, true, List.of())), List.of(), Content.Origin.EDIT, "고침", null);
	}

	private String attempt(Runnable action) {
		try { action.run(); return "성공"; }
		catch (ConflictException e) { return e.getMessage(); }
	}

	private <T> List<T> together(Callable<T> first, Callable<T> second) throws Exception {
		var start = new CountDownLatch(1);
		try (var pool = Executors.newFixedThreadPool(2)) {
			var a = pool.submit(() -> { start.await(); return first.call(); });
			var b = pool.submit(() -> { start.await(); return second.call(); });
			start.countDown();
			try { return List.of(a.get(20, TimeUnit.SECONDS), b.get(20, TimeUnit.SECONDS)); }
			finally { pool.shutdownNow(); }
		}
	}
}
