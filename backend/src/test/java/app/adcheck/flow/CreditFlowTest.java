package app.adcheck.flow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.awt.Color;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.JsonNode;

import app.adcheck.page.application.port.PagePainter;
import app.adcheck.platform.ai.LlmCall;
import app.adcheck.platform.ai.LlmClient;
import app.adcheck.platform.ai.LlmResult;
import app.adcheck.platform.job.JobWorker;
import app.adcheck.platform.job.PermanentJobFailure;
import app.adcheck.shared.application.port.OutputCredits;
import app.adcheck.shared.application.port.UnitOfWork;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.error.ConflictException;
import app.adcheck.support.ApiTest;
import app.adcheck.support.DemoLlmClient;
import app.adcheck.support.IntegrationTest;
import app.adcheck.support.Samples;

/**
 * 제작 크레딧: 요청할 때 1개 쓰고, 다 쓰면 쉬운 말로 거절하고, 작업이 실패하면 돌려주고(성공하면 그대로),
 * 운영자가 SQL로 요금제를 바꾸거나 더 줄 수 있고, 동시에 요청해도 남은 수보다 더 쓰지 않는다.
 * 테스트 설정의 한도는 무료 1000·유료 2000이다 (application-test.yml).
 */
@IntegrationTest
@Import(CreditFlowTest.FakeAi.class)
class CreditFlowTest extends ApiTest {

	static final String EMPTY = "이번 달 만들 수 있는 횟수(1000번)를 모두 썼어요. 다음 달 1일에 다시 채워져요";

	@TestConfiguration
	static class FakeAi {
		@Bean
		@Primary
		LlmClient demoLlm() {
			// aiGate를 걸면 AI 호출을 세고, 풀릴 때까지(최대 10초) 기다리게 한다
			return new DemoLlmClient() {
				@Override
				public LlmResult complete(LlmCall call) {
					var gate = aiGate;
					if (gate != null) {
						aiCalls.incrementAndGet();
						try {
							gate.await(10, TimeUnit.SECONDS);
						} catch (InterruptedException e) {
							Thread.currentThread().interrupt();
						}
					}
					return super.complete(call);
				}
			};
		}
	}

	static volatile CountDownLatch aiGate;
	static final AtomicInteger aiCalls = new AtomicInteger();

	@MockitoBean
	PagePainter painter;

	@Autowired
	JobWorker worker;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	OutputCredits credits;

	@Autowired
	UnitOfWork work;

	@BeforeEach
	void fakePainter() {
		doAnswer(inv -> List.of(Samples.photo(Color.ORANGE, Color.WHITE))).when(painter).paint(any());
	}

	@Test
	void requestSpendsAndEmptyMonthIsRefusedInPlainWords() throws Exception {
		User u = newUser();
		String product = productWithFacts(u, "크레딧");
		JsonNode fresh = json(getAs(u, "/api/me/credits").andExpect(status().isOk()));
		assertThat(fresh.path("plan").asString()).isEqualTo("FREE");
		assertThat(fresh.path("month").asString()).isEqualTo(YearMonth.now(ZoneId.of("Asia/Seoul")).toString());
		assertThat(fresh.path("allowance").asInt()).isEqualTo(1000);
		assertThat(fresh.path("used").asInt()).isZero();
		assertThat(fresh.path("remaining").asInt()).isEqualTo(1000);

		postAs(u, "/api/products/{id}/pages", Map.of("kind", "BLOG"), product).andExpect(status().isAccepted());
		drain();
		// 성공한 작업은 돌려주지 않는다
		assertThat(json(getAs(u, "/api/me/credits")).path("remaining").asInt()).isEqualTo(999);

		// 다 쓰면 거절하고, 글도 남기지 않는다
		setUsed(u, 1000);
		var refused = json(postAs(u, "/api/products/{id}/pages", Map.of("kind", "DETAIL"), product).andExpect(status().isConflict()));
		assertThat(refused.path("detail").asString()).isEqualTo(EMPTY);
		assertThat(json(getAs(u, "/api/products/{id}/pages", product)).size()).isEqualTo(1);
		assertThat(json(getAs(u, "/api/me/credits")).path("remaining").asInt()).isZero();

		// 운영자가 이번 달에 더 준 크레딧 (docs/credits.md의 SQL과 같은 모양)
		jdbc.sql("""
				insert into credit_months (user_id, month, extra) values (:u, :m, 2)
				on conflict (user_id, month) do update set extra = credit_months.extra + excluded.extra
				""").param("u", u.id()).param("m", thisMonth()).update();
		JsonNode granted = json(getAs(u, "/api/me/credits"));
		assertThat(granted.path("extra").asInt()).isEqualTo(2);
		assertThat(granted.path("remaining").asInt()).isEqualTo(2);
		postAs(u, "/api/products/{id}/pages", Map.of("kind", "BLOG"), product).andExpect(status().isAccepted());
		assertThat(json(getAs(u, "/api/me/credits")).path("remaining").asInt()).isEqualTo(1);
		drain();

		// 유료로 바꾸면 한도가 유료 값이 된다
		jdbc.sql("""
				insert into credit_plans (user_id, plan) values (:u, 'PAID')
				on conflict (user_id) do update set plan = excluded.plan, updated_at = now()
				""").param("u", u.id()).update();
		JsonNode paid = json(getAs(u, "/api/me/credits"));
		assertThat(paid.path("plan").asString()).isEqualTo("PAID");
		assertThat(paid.path("allowance").asInt()).isEqualTo(2000);
		assertThat(paid.path("remaining").asInt()).isEqualTo(2000 + 2 - 1001);

		getAs(null, "/api/me/credits").andExpect(status().isUnauthorized());
	}

	@Test
	void failedJobGivesTheCreditBackOnceAndRetrySpendsAgain() throws Exception {
		User u = newUser();
		String product = productWithFacts(u, "돌려주기");
		doThrow(new PermanentJobFailure("상세페이지를 그리지 못했습니다", null)).when(painter).paint(any());
		String id = json(postAs(u, "/api/products/{id}/pages", Map.of("kind", "DETAIL"), product)).path("id").asString();
		assertThat(json(getAs(u, "/api/me/credits")).path("used").asInt()).isEqualTo(1);
		drain();
		assertThat(json(getAs(u, "/api/pages/{id}", id)).path("status").asString()).isEqualTo("FAILED");
		assertThat(json(getAs(u, "/api/me/credits")).path("used").asInt()).isZero();

		// 같은 작업을 두 번 돌려주지 않는다
		UUID job = jdbc.sql("select job_id from credit_spends where user_id = :u").param("u", u.id()).query(UUID.class).single();
		credits.refund(new UserId(u.id()), job);
		assertThat(json(getAs(u, "/api/me/credits")).path("used").asInt()).isZero();

		// 다시 만들기는 새로 1개 쓰고, 성공하면 그대로 둔다
		fakePainter();
		postAs(u, "/api/pages/{id}/retry", Map.of(), id).andExpect(status().isAccepted());
		drain();
		assertThat(json(getAs(u, "/api/pages/{id}", id)).path("status").asString()).isEqualTo("DONE");
		assertThat(json(getAs(u, "/api/me/credits")).path("used").asInt()).isEqualTo(1);

		// 실패한 글도 크레딧이 없으면 다시 만들 수 없고, 글은 실패 상태로 남는다
		doThrow(new PermanentJobFailure("상세페이지를 그리지 못했습니다", null)).when(painter).paint(any());
		String second = json(postAs(u, "/api/products/{id}/pages", Map.of("kind", "DETAIL"), product)).path("id").asString();
		drain();
		setUsed(u, 1000);
		assertThat(json(postAs(u, "/api/pages/{id}/retry", Map.of(), second).andExpect(status().isConflict())).path("detail").asString())
				.isEqualTo(EMPTY);
		assertThat(json(getAs(u, "/api/pages/{id}", second)).path("status").asString()).isEqualTo("FAILED");
	}

	/** 인스타 광고: 남은 횟수가 없으면 요청 문장을 AI로 읽기 전에, 아무것도 저장하지 않고 같은 말로 거절한다 */
	@Test
	void emptyMonthRefusesAdBeforeAiAndSavesNothing() throws Exception {
		User u = newUser();
		String product = productWithFacts(u, "광고 크레딧");
		setUsed(u, 1000);
		String before = json(getAs(u, "/api/products/{id}", product)).toString();
		String brands = json(getAs(u, "/api/brands")).toString();
		// 요청 문장이 있어 AI가 읽어야 하는 요청
		var withText = json(postAs(u, "/api/requests", Map.of("productId", product, "text", "텀블러 광고 만들어줘",
				"target", "새 대상", "genre", "FASHION")).andExpect(status().isConflict()));
		assertThat(withText.path("detail").asString()).isEqualTo(EMPTY);
		// 문장 없이 바로 제작에 들어갈 수 있는 요청
		var complete = json(postAs(u, "/api/requests", Map.of("productId", product, "goal", "PURCHASE", "template", "PRODUCT_INTRO",
				"keyFactId", "fact_01")).andExpect(status().isConflict()));
		assertThat(complete.path("detail").asString()).isEqualTo(EMPTY);
		assertThat(json(getAs(u, "/api/requests")).size()).isZero();
		assertThat(jdbc.sql("select count(*) from ai_usage where user_id = :u").param("u", u.id()).query(Integer.class).single()).isZero();
		assertThat(json(getAs(u, "/api/products/{id}", product)).toString()).isEqualTo(before);
		assertThat(json(getAs(u, "/api/brands")).toString()).isEqualTo(brands);
	}

	/** 잠금 범위가 다른 요청(글·인스타)이 동시에 와도 DB 한 문장으로 세므로 남은 수만큼만 쓴다 */
	@Test
	void parallelSpendsNeverGoPastTheLimit() throws Exception {
		User u = newUser();
		createBrand(u, "동시");
		UserId user = new UserId(u.id());
		setUsed(u, 997);
		int tries = 10;
		var start = new CountDownLatch(1);
		List<Future<Boolean>> results = new ArrayList<>();
		try (var pool = Executors.newFixedThreadPool(tries)) {
			for (int i = 0; i < tries; i++) {
				String scope = "credit-test-" + i;
				results.add(pool.submit(() -> {
					start.await(5, TimeUnit.SECONDS);
					try {
						work.locked(user, scope, () -> credits.spend(user, UUID::randomUUID));
						return true;
					} catch (ConflictException e) {
						return false;
					}
				}));
			}
			start.countDown();
			int spent = 0;
			for (var r : results) if (r.get(30, TimeUnit.SECONDS)) spent++;
			assertThat(spent).isEqualTo(3);
		}
		assertThat(json(getAs(u, "/api/me/credits")).path("used").asInt()).isEqualTo(1000);
		assertThat(jdbc.sql("select count(*) from credit_spends where user_id = :u").param("u", u.id()).query(Integer.class).single())
				.isEqualTo(3);
	}

	/** 실패 기록과 환급 사이에 서버가 꺼져 못 돌려준 크레딧은 recover 주기에 찾아 한 번만 돌려준다 */
	@Test
	void missedRefundOfFailedJobIsGivenBackByRecover() throws Exception {
		User u = newUser();
		String product = productWithFacts(u, "놓친 환급");
		doThrow(new PermanentJobFailure("상세페이지를 그리지 못했습니다", null)).when(painter).paint(any());
		String failed = json(postAs(u, "/api/products/{id}/pages", Map.of("kind", "DETAIL"), product)).path("id").asString();
		drain();
		assertThat(json(getAs(u, "/api/pages/{id}", failed)).path("status").asString()).isEqualTo("FAILED");
		fakePainter();
		postAs(u, "/api/products/{id}/pages", Map.of("kind", "BLOG"), product).andExpect(status().isAccepted());
		drain();
		// 실패 기록은 남았는데 환급 전에 꺼진 상태를 만든다 (쓴 수 2, 돌려준 표시 없음)
		jdbc.sql("update credit_spends set refunded_at = null where user_id = :u").param("u", u.id()).update();
		setUsed(u, 2);

		worker.recover();
		// 실패한 작업 하나만 돌려준다. 성공한 작업은 그대로
		assertThat(json(getAs(u, "/api/me/credits")).path("used").asInt()).isEqualTo(1);
		assertThat(jdbc.sql("select count(*) from credit_spends where user_id = :u and refunded_at is not null").param("u", u.id())
				.query(Integer.class).single()).isEqualTo(1);
		// 다시 돌려도 두 번 돌려주지 않는다
		worker.recover();
		assertThat(json(getAs(u, "/api/me/credits")).path("used").asInt()).isEqualTo(1);
	}

	/**
	 * 마지막 크레딧에 인스타 광고 두 요청이 동시에 오면, AI를 부르기 전에 하나만 크레딧을 잡고 다른 하나는 AI 없이 거절된다.
	 * (전에는 둘 다 "남았는지"만 보고 AI를 부른 뒤 등록할 때에야 하나가 막혔다)
	 */
	@Test
	void lastCreditLetsOnlyOneAdRequestCallAi() throws Exception {
		User u = newUser();
		String product = productWithFacts(u, "마지막 크레딧");
		setUsed(u, 999);
		var ask = Map.of("productId", product, "text", "텀블러 광고 만들어줘", "goal", "PURCHASE", "template", "PRODUCT_INTRO",
				"keyFactId", "fact_01");
		aiCalls.set(0);
		aiGate = new CountDownLatch(1);
		try (var pool = Executors.newSingleThreadExecutor()) {
			Future<Integer> first = pool.submit(() -> postAs(u, "/api/requests", ask).andReturn().getResponse().getStatus());
			long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
			while (aiCalls.get() == 0 && System.nanoTime() < until) Thread.sleep(10);
			// 첫 요청이 크레딧을 잡은 채 AI를 부르는 중이다
			assertThat(aiCalls.get()).isEqualTo(1);
			var second = json(postAs(u, "/api/requests", ask).andExpect(status().isConflict()));
			assertThat(second.path("detail").asString()).isEqualTo(EMPTY);
			assertThat(aiCalls.get()).as("두 번째 요청은 AI를 부르지 않는다").isEqualTo(1);
			aiGate.countDown();
			assertThat(first.get(30, TimeUnit.SECONDS)).isLessThan(300);
		} finally {
			aiGate = null;
		}
		// 잡아 둔 크레딧은 작업으로 이어졌거나 놓였다. 한도를 넘지 않는다
		assertThat(json(getAs(u, "/api/me/credits")).path("used").asInt()).isBetween(999, 1000);
		assertThat(jdbc.sql("select count(*) from credit_spends where user_id = :u and held_until is not null and refunded_at is null")
				.param("u", u.id()).query(Integer.class).single()).isZero();
		drain();
	}

	/** 잡아 둔 채 서버가 꺼져 놓지 못한 크레딧은 기한이 지나면 recover가 한 번만 돌려준다 */
	@Test
	void expiredHoldIsGivenBackOnce() throws Exception {
		User u = newUser();
		createBrand(u, "잡아 둔 크레딧");
		UserId user = new UserId(u.id());
		UUID hold = credits.hold(user);
		assertThat(json(getAs(u, "/api/me/credits")).path("used").asInt()).isEqualTo(1);
		jdbc.sql("update credit_spends set held_until = now() - interval '1 minute' where job_id = :h").param("h", hold).update();
		worker.recover();
		assertThat(json(getAs(u, "/api/me/credits")).path("used").asInt()).isZero();
		worker.recover();
		credits.refund(user, hold);
		assertThat(json(getAs(u, "/api/me/credits")).path("used").asInt()).isZero();
		// 기한이 지나 돌려받은 뒤 작업을 등록하면 새로 쓴다
		UUID job = work.locked(user, "hold-test", () -> credits.spend(user, hold, UUID::randomUUID));
		assertThat(json(getAs(u, "/api/me/credits")).path("used").asInt()).isEqualTo(1);
		assertThat(jdbc.sql("select count(*) from credit_spends where job_id = :j and held_until is null").param("j", job)
				.query(Integer.class).single()).isEqualTo(1);
	}

	/**
	 * 쓰는 중인 잡아 둔 크레딧은 기한을 늘리므로, 회수 주기가 기한이 지난 것으로 읽은 뒤라도 돌려주지 않는다
	 * (돌려주는 문장 안에서 기한을 다시 본다). 전에는 읽은 목록대로 돌려줘, 쓰는 중인 마지막 크레딧을 다른 요청이 또 잡을 수 있었다
	 */
	@Test
	void holdKeptAliveIsNotGivenBackByALateExpiry() throws Exception {
		User u = newUser();
		createBrand(u, "늘린 크레딧");
		UserId user = new UserId(u.id());
		UUID hold = credits.hold(user);
		jdbc.sql("update credit_spends set held_until = now() - interval '1 minute' where job_id = :h").param("h", hold).update();
		// 회수 주기가 기한이 지난 것으로 읽은 직후, 요청이 아직 살아 있어 기한을 늘렸다
		credits.keep(user, hold);
		assertThat(credits.expire(user, hold)).isFalse();
		worker.recover();
		assertThat(json(getAs(u, "/api/me/credits")).path("used").asInt()).isEqualTo(1);
		credits.refund(user, hold);
		assertThat(json(getAs(u, "/api/me/credits")).path("used").asInt()).isZero();
	}

	/**
	 * 기한이 지난 잡아 둔 크레딧으로는 작업을 등록하지 않는다 (지난 것은 돌려받고 새로 쓴다).
	 * 전에는 기한이 지난 것도 그대로 써, 같은 때 회수 주기가 돌려주면 크레딧 하나로 작업이 등록됐다.
	 * 마지막 크레딧이어도 자기가 잡아 둔 것 때문에 거절되지 않는다
	 */
	@Test
	void expiredHoldIsNotUsedForAJob() throws Exception {
		User u = newUser();
		createBrand(u, "지난 크레딧");
		UserId user = new UserId(u.id());
		setUsed(u, 999);
		UUID hold = credits.hold(user);
		jdbc.sql("update credit_spends set held_until = now() - interval '1 minute' where job_id = :h").param("h", hold).update();
		UUID job = work.locked(user, "hold-test", () -> credits.spend(user, hold, UUID::randomUUID));
		assertThat(jdbc.sql("select count(*) from credit_spends where job_id = :h and refunded_at is not null")
				.param("h", hold).query(Integer.class).single()).as("지난 것은 돌려받았다").isEqualTo(1);
		assertThat(json(getAs(u, "/api/me/credits")).path("used").asInt()).isEqualTo(1000);
		worker.recover();
		assertThat(json(getAs(u, "/api/me/credits")).path("used").asInt()).isEqualTo(1000);
		assertThat(jdbc.sql("select count(*) from credit_spends where job_id = :j and refunded_at is null").param("j", job)
				.query(Integer.class).single()).isEqualTo(1);
	}

	/** 만드는 중(대기 포함)에 지운 글은 받은 것이 없으니 크레딧을 한 번만 돌려준다 */
	@Test
	void pageDeletedWhileBeingMadeGivesTheCreditBackOnce() throws Exception {
		User u = newUser();
		String product = productWithFacts(u, "지운 글");
		String id = json(postAs(u, "/api/products/{id}/pages", Map.of("kind", "BLOG"), product)).path("id").asString();
		assertThat(json(getAs(u, "/api/me/credits")).path("used").asInt()).isEqualTo(1);
		call(u, delete("/api/pages/{id}", id)).andExpect(status().is2xxSuccessful());
		drain();
		assertThat(json(getAs(u, "/api/me/credits")).path("used").asInt()).isZero();
		worker.recover();
		assertThat(json(getAs(u, "/api/me/credits")).path("used").asInt()).isZero();
		assertThat(jdbc.sql("select count(*) from credit_spends where user_id = :u and refunded_at is not null").param("u", u.id())
				.query(Integer.class).single()).isEqualTo(1);
	}

	/**
	 * 실패를 적은 뒤 처리기의 뒤처리(글을 실패로) 전에 서버가 꺼지면 글이 "만드는 중"으로 남았다.
	 * recover가 글을 실패로 끝내고 크레딧은 한 번만 돌려준다
	 */
	@Test
	void crashBeforeFailureHandlerIsFinishedByRecover() throws Exception {
		User u = newUser();
		String product = productWithFacts(u, "뒤처리");
		doThrow(new PermanentJobFailure("상세페이지를 그리지 못했습니다", null)).when(painter).paint(any());
		String id = json(postAs(u, "/api/products/{id}/pages", Map.of("kind", "DETAIL"), product)).path("id").asString();
		drain();
		assertThat(json(getAs(u, "/api/pages/{id}", id)).path("status").asString()).isEqualTo("FAILED");
		// 실패만 적고(환급도 못 하고) 꺼진 상태를 만든다: 글은 만드는 중, 작업은 실패, 뒤처리 표시 없음
		jdbc.sql("update pages set status = 'RUNNING', error = null where id = cast(:id as uuid)").param("id", id).update();
		jdbc.sql("""
				update jobs set failure_handled_at = null, updated_at = now() - interval '2 minutes'
				where user_id = :u and kind = 'PAGE'
				""").param("u", u.id()).update();
		jdbc.sql("update credit_spends set refunded_at = null where user_id = :u").param("u", u.id()).update();
		setUsed(u, 1);

		worker.recover();
		assertThat(json(getAs(u, "/api/pages/{id}", id)).path("status").asString()).isEqualTo("FAILED");
		assertThat(json(getAs(u, "/api/me/credits")).path("used").asInt()).isZero();
		worker.recover();
		assertThat(json(getAs(u, "/api/me/credits")).path("used").asInt()).isZero();
		// 다시 만들 수 있다 (실패한 글)
		fakePainter();
		postAs(u, "/api/pages/{id}/retry", Map.of(), id).andExpect(status().isAccepted());
		drain();
		assertThat(json(getAs(u, "/api/pages/{id}", id)).path("status").asString()).isEqualTo("DONE");
	}

	private void setUsed(User u, int used) {
		jdbc.sql("""
				insert into credit_months (user_id, month, used) values (:u, :m, :used)
				on conflict (user_id, month) do update set used = excluded.used
				""").param("u", u.id()).param("m", thisMonth()).param("used", used).update();
	}

	private static LocalDate thisMonth() {
		return YearMonth.now(ZoneId.of("Asia/Seoul")).atDay(1);
	}

	private String productWithFacts(User u, String brand) throws Exception {
		String product = createProduct(u, brand);
		addFact(u, product, "보온 12시간", "자체 시험 결과");
		addFact(u, product, "무게 280g", "실측");
		return product;
	}

	/** 대기열은 모든 테스트가 같이 쓰므로, 남은 작업까지 전부 처리한다 */
	private void drain() {
		while (worker.runOnce()) {
		}
	}
}
