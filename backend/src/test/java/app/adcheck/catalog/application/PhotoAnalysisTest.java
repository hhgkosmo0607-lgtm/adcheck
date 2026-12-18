package app.adcheck.catalog.application;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import app.adcheck.catalog.application.port.*;
import app.adcheck.catalog.domain.Asset;
import app.adcheck.shared.domain.PhotoFocus;
import app.adcheck.shared.domain.TryLater;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.ai.AiCaller;

/** 실제 AI 없이 대기 복구·동시 제한·수정/삭제 경쟁과 실패 종결을 확인한다. */
class PhotoAnalysisTest {
    final UserId user = new UserId(UUID.randomUUID());
    final UUID product = UUID.randomUUID();
    final MemoryStore store = new MemoryStore();
    final BrandStore brands = mock(BrandStore.class);
    final PhotoFiles files = mock(PhotoFiles.class);
    final PhotoKindFinder kinds = mock(PhotoKindFinder.class);
    final PhotoFocus focus = new PhotoFocus(0.2, 0.1, 0.5, 0.8);

    PhotoAnalysis runner(int count) {
        when(brands.productPhotos(user, product)).thenAnswer(inv -> List.copyOf(store.photos.values()));
        when(files.read(any())).thenReturn(new byte[]{1});
        when(kinds.analyzeWithFallback(eq(user), eq(product), any(), any(), any()))
                .thenReturn(new PhotoKindFinder.Found(Asset.Kind.DETAIL, focus));
        return new PhotoAnalysis(store, brands, files, kinds, count);
    }

    Asset pending() {
        var photo = new Asset(UUID.randomUUID(), UUID.randomUUID(), product, Asset.Kind.PRODUCT,
                "p.jpg", "image/jpeg", "p.jpg", null, Asset.AnalysisStatus.PENDING);
        store.photos.put(photo.id(), photo);
        return photo;
    }

    @Test void pendingPhotosSurviveRestartAndCompleteKindFocusAndStatus() throws Exception {
        var photo = pending();
        try (var stopped = runner(2)) { /* 저장 후 실행하지 않고 서버 종료 */ }
        try (var restarted = runner(2)) {
            restarted.poll();
            restarted.analyze(user, photo.id()).get(3, TimeUnit.SECONDS);
            var saved = store.photos.get(photo.id());
            assertThat(saved.kind()).isEqualTo(Asset.Kind.DETAIL);
            assertThat(saved.focus()).isEqualTo(focus);
            assertThat(saved.analysisStatus()).isEqualTo(Asset.AnalysisStatus.AI);
            restarted.finishPending(user, product);
            verify(kinds, times(1)).analyzeWithFallback(any(), any(), any(), any(), any());
        }
    }

    @Test void deletedPhotosProductsAndAccountsAreSkipped() {
        var photo = pending();
        store.photos.clear(); // 삭제된 계정·제품·사진은 저장소의 대기 조회에서 빠진다.
        try (var analysis = runner(2)) {
            analysis.analyze(user, photo.id()).join();
            verifyNoInteractions(files, kinds);
        }
    }

    @Test void userChangeDuringAiIsNeverOverwritten() throws Exception {
        var photo = pending();
        var started = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        try (var analysis = runner(2)) {
            when(kinds.analyzeWithFallback(any(), any(), any(), any(), any())).thenAnswer(inv -> {
                started.countDown();
                assertThat(release.await(3, TimeUnit.SECONDS)).isTrue();
                return new PhotoKindFinder.Found(Asset.Kind.DETAIL, focus);
            });
            var job = analysis.analyze(user, photo.id());
            assertThat(started.await(3, TimeUnit.SECONDS)).isTrue();
            store.photos.put(photo.id(), photo.withUserKind(Asset.Kind.SCENE));
            release.countDown();
            job.get(3, TimeUnit.SECONDS);
            assertThat(store.photos.get(photo.id())).isEqualTo(photo.withUserKind(Asset.Kind.SCENE));
        } finally { release.countDown(); }
    }

    @Test void readFailureKeepsDefaultAndIsNotRetried() {
        var photo = pending();
        try (var analysis = runner(2)) {
            when(files.read(any())).thenThrow(new IllegalStateException("읽기 실패"));
            analysis.finishPending(user, product);
            analysis.finishPending(user, product);
            assertThat(store.photos.get(photo.id()).analysisStatus()).isEqualTo(Asset.AnalysisStatus.AI);
            assertThat(store.photos.get(photo.id()).kind()).isEqualTo(photo.kind());
            verify(files, times(1)).read(any());
            verifyNoInteractions(kinds);
        }
    }

    @Test void samePhotoSharesWorkAndAllCallersRespectConcurrency() throws Exception {
        var photos = List.of(pending(), pending(), pending(), pending());
        var started = new CountDownLatch(2);
        var release = new CountDownLatch(1);
        var active = new AtomicInteger();
        var max = new AtomicInteger();
        try (var analysis = runner(2)) {
            when(kinds.analyzeWithFallback(any(), any(), any(), any(), any())).thenAnswer(inv -> {
                max.accumulateAndGet(active.incrementAndGet(), Math::max);
                started.countDown();
                try {
                    assertThat(release.await(3, TimeUnit.SECONDS)).isTrue();
                    return new PhotoKindFinder.Found(Asset.Kind.DETAIL, focus);
                } finally { active.decrementAndGet(); }
            });
            var first = analysis.analyze(user, photos.getFirst().id());
            assertThat(analysis.analyze(user, photos.getFirst().id())).isSameAs(first);
            var jobs = photos.stream().map(p -> analysis.analyze(user, p.id())).toList();
            assertThat(started.await(3, TimeUnit.SECONDS)).isTrue();
            assertThat(active.get()).isEqualTo(2);
            release.countDown();
            for (var job : jobs) job.get(3, TimeUnit.SECONDS);
            assertThat(max.get()).isEqualTo(2);
            verify(kinds, times(4)).analyzeWithFallback(any(), any(), any(), any(), any());
        } finally { release.countDown(); }
    }

    @Test void photoExecutorBindsCallerEvenWithoutRequestContext() throws Exception {
        var photo = pending();
        try (var analysis = runner(1)) {
            when(kinds.analyzeWithFallback(any(), any(), any(), any(), any())).thenAnswer(inv -> {
                assertThat(AiCaller.USER.get()).isEqualTo(user);
                return new PhotoKindFinder.Found(Asset.Kind.DETAIL, focus);
            });
            analysis.analyze(user, photo.id()).get(3, TimeUnit.SECONDS);
            assertThat(AiCaller.USER.isBound()).isFalse();
        }
    }

    /** 대기 사진을 DB에서 읽는 사이에 종료가 시작되면, 읽은 사진도 실행기에 넘기지 않는다 (사진은 대기로 남는다) */
    @Test void shutdownWhileReadingPendingPhotosSubmitsNothing() {
        var photo = pending();
        var analysis = new PhotoAnalysis(new PhotoAnalysisStore() {
            public List<Pending> pending(int limit, Duration lease) {
                var found = store.pending(limit, lease);
                stopper[0].stopPolling();
                return found;
            }
            public Optional<Asset> pendingPhoto(UserId owner, UUID id) { return store.pendingPhoto(owner, id); }
            public Optional<Claimed> claim(UserId owner, UUID id, Duration lease) { return store.claim(owner, id, lease); }
            public boolean renew(UserId owner, UUID id, UUID token) { return store.renew(owner, id, token); }
            public boolean complete(UserId owner, Asset analyzed, UUID token) { return store.complete(owner, analyzed, token); }
        }, brands, files, kinds, 1);
        stopper[0] = analysis;
        analysis.poll();
        analysis.close();
        verify(kinds, never()).analyzeWithFallback(any(), any(), any(), any(), any());
        assertThat(store.photos.get(photo.id()).needsAnalysis()).isTrue();
    }

    final PhotoAnalysis[] stopper = new PhotoAnalysis[1];

    /**
     * 분석 중 Error(스택 넘침·메모리 부족 등)가 나도 기다리는 쪽에 알린다. 전에는 RuntimeException만 알려
     * 광고 작업이 끝나지 않는 기다림에 빠지고 작업 생존 신호만 계속 보냈다
     */
    @Test void errorDuringAnalysisStillEndsTheWait() {
        var photo = pending();
        try (var analysis = runner(1)) {
            doThrow(new StackOverflowError("시험")).when(kinds).analyzeWithFallback(any(), any(), any(), any(), any());
            assertThatThrownBy(() -> analysis.analyze(user, photo.id()).get(3, TimeUnit.SECONDS))
                    .isInstanceOf(ExecutionException.class).hasCauseInstanceOf(StackOverflowError.class);
        }
    }

    /**
     * 다른 서버가 가져간 사진이 기다려도 끝나지 않으면, 광고 작업은 분석 전 사진으로 만들지 않고 미룬다 (TryLater).
     * 전에는 기다리다 그냥 진행해 기본 종류의 사진으로 광고를 만들었다
     */
    @Test void photoHeldByAnotherServerDefersTheAdJob() {
        var photo = pending();
        store.claimed.put(photo.id(), UUID.randomUUID()); // 다른 서버가 가져가 분석 중
        try (var analysis = runner(1).waitingForOtherServers(Duration.ofMillis(200), Duration.ofMillis(20))) {
            assertThatThrownBy(() -> analysis.finishPending(user, product)).isInstanceOf(TryLater.class);
        }
        verify(kinds, never()).analyzeWithFallback(any(), any(), any(), any(), any());
    }

    /**
     * 한 사진의 기한 늘리기가 DB 잠금에 막혀도 다른 사진의 기한은 계속 늘린다.
     * 전에는 늘리기 스레드가 하나라, 막힌 한 사진 때문에 함께 분석하던 사진의 기한도 지나 다른 서버가 AI를 또 불렀다
     */
    @Test void blockedRenewDoesNotStopOtherPhotosRenewing() throws Exception {
        var first = pending();
        var second = pending();
        var stuck = new CountDownLatch(1);
        var blocked = new java.util.concurrent.atomic.AtomicReference<UUID>();
        var renewed = new ConcurrentHashMap<UUID, AtomicInteger>();
        var gate = new CountDownLatch(1);
        when(kinds.analyzeWithFallback(any(), any(), any(), any(), any())).thenAnswer(inv -> {
            gate.await(5, TimeUnit.SECONDS);
            return new PhotoKindFinder.Found(Asset.Kind.DETAIL, null);
        });
        var analysis = new PhotoAnalysis(new PhotoAnalysisStore() {
            public List<Pending> pending(int limit, Duration lease) { return store.pending(limit, lease); }
            public Optional<Asset> pendingPhoto(UserId owner, UUID id) { return store.pendingPhoto(owner, id); }
            public Optional<Claimed> claim(UserId owner, UUID id, Duration lease) { return store.claim(owner, id, lease); }
            public boolean renew(UserId owner, UUID id, UUID token) {
                renewed.computeIfAbsent(id, k -> new AtomicInteger()).incrementAndGet();
                if (blocked.compareAndSet(null, id) || id.equals(blocked.get())) {
                    try { stuck.await(10, TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                }
                return store.renew(owner, id, token);
            }
            public boolean complete(UserId owner, Asset analyzed, UUID token) { return store.complete(owner, analyzed, token); }
        }, brands, files, kinds, 2).leasing(Duration.ofSeconds(5), Duration.ofMillis(50), Duration.ofSeconds(10));
        try (analysis) {
            var a = analysis.analyze(user, first.id());
            var b = analysis.analyze(user, second.id());
            long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while (System.nanoTime() < until && renewed.entrySet().stream()
                    .noneMatch(e -> !e.getKey().equals(blocked.get()) && e.getValue().get() >= 3))
                Thread.sleep(20);
            UUID other = blocked.get().equals(first.id()) ? second.id() : first.id();
            assertThat(renewed.get(other)).as("막히지 않은 사진은 계속 늘린다").isNotNull();
            assertThat(renewed.get(other).get()).isGreaterThanOrEqualTo(3);
            assertThat(renewed.get(blocked.get()).get()).as("막힌 사진은 끝날 때까지 다시 띄우지 않는다").isEqualTo(1);
            stuck.countDown();
            gate.countDown();
            a.get(5, TimeUnit.SECONDS);
            b.get(5, TimeUnit.SECONDS);
        }
    }

    @Test void invalidConcurrencyIsRejected() {
        for (int count : new int[]{0, 3}) assertThatThrownBy(() -> runner(count)).isInstanceOf(IllegalArgumentException.class);
    }

    class MemoryStore implements PhotoAnalysisStore {
        final ConcurrentHashMap<UUID, Asset> photos = new ConcurrentHashMap<>();
        public List<Pending> pending(int limit, Duration lease) {
            return photos.values().stream().filter(Asset::needsAnalysis).limit(limit).map(p -> new Pending(user, p.id())).toList();
        }
        final ConcurrentHashMap<UUID, UUID> claimed = new ConcurrentHashMap<>();
        public Optional<Asset> pendingPhoto(UserId owner, UUID id) { return Optional.ofNullable(photos.get(id)).filter(Asset::needsAnalysis); }
        /** DB처럼: 분석 전이고 아무도 가져가지 않았을 때만 */
        public Optional<Claimed> claim(UserId owner, UUID id, Duration lease) {
            UUID token = UUID.randomUUID();
            return pendingPhoto(owner, id).filter(p -> claimed.putIfAbsent(id, token) == null).map(p -> new Claimed(p, token));
        }
        public boolean renew(UserId owner, UUID id, UUID token) { return token.equals(claimed.get(id)); }
        public boolean complete(UserId owner, Asset analyzed, UUID token) {
            if (!claimed.remove(analyzed.id(), token)) return false;
            photos.computeIfPresent(analyzed.id(), (id, current) -> current.analyzed(analyzed.kind(), analyzed.focus()));
            return true;
        }
    }
}
