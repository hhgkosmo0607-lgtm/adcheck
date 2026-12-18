package app.adcheck.catalog.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.sql.Types;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

import app.adcheck.catalog.application.port.BrandStore;
import app.adcheck.catalog.application.port.PhotoAnalysisStore;
import app.adcheck.catalog.application.port.PhotoFiles;
import app.adcheck.catalog.domain.Asset;
import app.adcheck.shared.domain.UserId;
import app.adcheck.support.IntegrationTest;

/**
 * 서버 두 대(PhotoAnalysis 두 개)가 같은 DB를 볼 때 같은 사진을 함께 분석하지 않는다 (docs/deploy.md 7장 2).
 * 전에는 둘 다 "분석 전"인 것만 보고 AI를 불렀다.
 */
@IntegrationTest
class PhotoClaimTest {

	@Autowired
	PhotoAnalysisStore store;

	@Autowired
	JdbcClient jdbc;

	final UserId user = new UserId(UUID.randomUUID());
	final UUID brand = UUID.randomUUID();
	final UUID product = UUID.randomUUID();
	static final Duration LEASE = Duration.ofMinutes(2);

	private UUID pendingPhoto(String claimedAgo) {
		if (jdbc.sql("select count(*) from users where id = :u").param("u", user.value()).query(Integer.class).single() == 0) {
			jdbc.sql("insert into users (id, email) values (:u, :e)").param("u", user.value()).param("e", user.value() + "@photo.test").update();
			jdbc.sql("insert into brands (id, user_id, name) values (:b, :u, '사진 가져가기')").param("b", brand).param("u", user.value()).update();
			jdbc.sql("insert into products (id, user_id, brand_id, name) values (:p, :u, :b, '가방')").param("p", product)
					.param("u", user.value()).param("b", brand).update();
		}
		UUID id = UUID.randomUUID();
		jdbc.sql("""
				insert into assets (id, user_id, brand_id, product_id, kind, storage_path, content_type, analysis_status, analysis_claimed_at)
				values (:id, :u, :b, :p, 'PRODUCT', 'p.jpg', 'image/jpeg', 'PENDING', now() - cast(:ago as interval))
				""").param("id", id).param("u", user.value()).param("b", brand).param("p", product)
				.param("ago", claimedAgo == null ? null : claimedAgo, Types.VARCHAR).update();
		return id;
	}

	@Test
	void twoServersNeverAnalyseTheSamePhotoTogether() throws Exception {
		UUID photo = pendingPhoto(null);
		var gate = new CountDownLatch(1);
		var calls = new AtomicInteger();
		PhotoKindFinder kinds = mock(PhotoKindFinder.class);
		when(kinds.analyzeWithFallback(any(), any(), any(), any(), any())).thenAnswer(inv -> {
			calls.incrementAndGet();
			gate.await(5, TimeUnit.SECONDS);
			return new PhotoKindFinder.Found(Asset.Kind.DETAIL, null);
		});
		PhotoFiles files = mock(PhotoFiles.class);
		when(files.read(any())).thenReturn(new byte[] { 1 });
		BrandStore brands = mock(BrandStore.class);
		try (var a = new PhotoAnalysis(store, brands, files, kinds, 1); var b = new PhotoAnalysis(store, brands, files, kinds, 1)) {
			var first = a.analyze(user, photo);
			long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
			while (calls.get() == 0 && System.nanoTime() < until) Thread.sleep(10);
			assertThat(calls.get()).isEqualTo(1);
			// 다른 서버(B)는 A가 분석 중인 사진을 대기 목록에서 보지 못하고, 직접 분석하려 해도 AI를 부르지 않는다
			assertThat(store.pending(1000, LEASE)).extracting(PhotoAnalysisStore.Pending::photoId).doesNotContain(photo);
			b.analyze(user, photo).get(10, TimeUnit.SECONDS);
			assertThat(calls.get()).isEqualTo(1);
			gate.countDown();
			first.get(10, TimeUnit.SECONDS);
		}
		assertThat(jdbc.sql("select analysis_status from assets where id = :id").param("id", photo).query(String.class).single())
				.isEqualTo("AI");
	}

	/** 같은 사진을 동시에 가져가도 한 번만 된다. 가져간 서버가 꺼져 기한이 지나면 다시 가져갈 수 있다 */
	@Test
	void claimIsGivenOnceAndExpiresAfterTheLease() {
		UUID fresh = pendingPhoto(null);
		assertThat(store.claim(user, fresh, LEASE)).isPresent();
		assertThat(store.claim(user, fresh, LEASE)).isEmpty();
		assertThat(store.pendingPhoto(user, fresh)).isPresent();

		UUID abandoned = pendingPhoto("3 minutes");
		assertThat(store.pending(1000, LEASE)).extracting(PhotoAnalysisStore.Pending::photoId).contains(abandoned);
		assertThat(store.claim(user, abandoned, LEASE)).isPresent();
		assertThat(store.claim(user, abandoned, LEASE)).isEmpty();
	}

	/**
	 * 분석이 기한보다 오래 걸려도 가져간 서버가 살아 있으면 다른 서버가 가져가지 못한다 (분석하는 동안 기한을 늘린다).
	 * 전에는 10분이 지나면 살아 있는 분석이 있어도 다른 서버가 다시 가져가 AI를 또 불렀다
	 */
	@Test
	void slowAnalysisKeepsItsClaimWhileRenewing() throws Exception {
		UUID photo = pendingPhoto(null);
		var gate = new CountDownLatch(1);
		var calls = new AtomicInteger();
		PhotoKindFinder kinds = mock(PhotoKindFinder.class);
		when(kinds.analyzeWithFallback(any(), any(), any(), any(), any())).thenAnswer(inv -> {
			calls.incrementAndGet();
			gate.await(10, TimeUnit.SECONDS);
			return new PhotoKindFinder.Found(Asset.Kind.DETAIL, null);
		});
		PhotoFiles files = mock(PhotoFiles.class);
		when(files.read(any())).thenReturn(new byte[] { 1 });
		Duration lease = Duration.ofSeconds(1);
		try (var a = new PhotoAnalysis(store, mock(BrandStore.class), files, kinds, 1)
				.leasing(lease, Duration.ofMillis(200), Duration.ofSeconds(10))) {
			var first = a.analyze(user, photo);
			long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
			while (calls.get() == 0 && System.nanoTime() < until) Thread.sleep(10);
			Thread.sleep(2_000); // 기한(1초)의 두 배가 지났다
			assertThat(store.claim(user, photo, lease)).isEmpty();
			assertThat(store.pending(1000, lease)).extracting(PhotoAnalysisStore.Pending::photoId).doesNotContain(photo);
			gate.countDown();
			first.get(10, TimeUnit.SECONDS);
		}
		assertThat(calls.get()).isEqualTo(1);
	}

	/**
	 * 분석 중 서버가 거듭 꺼진 사진(사진 때문일 수 있다)은 정한 횟수 뒤 기본 종류로 끝낸다.
	 * 전에는 분석 전으로 영영 남아, 그 사진을 기다리는 광고 작업도 끝나지 않았다
	 */
	@Test
	void photoThatKeepsCrashingEndsWithTheDefaultKind() {
		UUID photo = pendingPhoto(null);
		for (int i = 0; i < PhotoAnalysisStore.MAX_TRIES; i++) {
			assertThat(store.claim(user, photo, LEASE)).as("%d번째", i + 1).isPresent();
			// 분석하던 서버가 꺼져 기한이 지났다
			jdbc.sql("update assets set analysis_claimed_at = now() - interval '3 minutes' where id = :id").param("id", photo).update();
		}
		assertThat(store.claim(user, photo, LEASE)).isEmpty();
		assertThat(store.pendingPhoto(user, photo)).isEmpty();
		assertThat(jdbc.sql("select analysis_status || '/' || kind from assets where id = :id").param("id", photo).query(String.class).single())
				.isEqualTo("AI/PRODUCT");
	}

	/** 기한이 지나 다른 서버가 가져간 뒤 원래 서버가 늦게 끝내도 결과를 저장하지 않는다 (가져간 표가 다르다) */
	@Test
	void lateResultAfterTheClaimMovedIsDropped() {
		UUID photo = pendingPhoto(null);
		var a = store.claim(user, photo, LEASE).orElseThrow();
		jdbc.sql("update assets set analysis_claimed_at = now() - interval '3 minutes' where id = :id").param("id", photo).update();
		var b = store.claim(user, photo, LEASE).orElseThrow();
		assertThat(store.renew(user, photo, a.token())).isFalse();
		assertThat(store.complete(user, a.photo().analyzed(Asset.Kind.SCENE, null), a.token())).isFalse();
		assertThat(store.pendingPhoto(user, photo)).isPresent();
		assertThat(store.complete(user, b.photo().analyzed(Asset.Kind.DETAIL, null), b.token())).isTrue();
		assertThat(jdbc.sql("select kind from assets where id = :id").param("id", photo).query(String.class).single()).isEqualTo("DETAIL");
	}
}
