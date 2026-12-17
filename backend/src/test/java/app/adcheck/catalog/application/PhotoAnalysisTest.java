package app.adcheck.catalog.application;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import app.adcheck.catalog.application.port.*;
import app.adcheck.catalog.domain.Asset;
import app.adcheck.shared.domain.PhotoFocus;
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
            public List<Pending> pending(int limit) {
                var found = store.pending(limit);
                stopper[0].stopPolling();
                return found;
            }
            public Optional<Asset> pendingPhoto(UserId owner, UUID id) { return store.pendingPhoto(owner, id); }
            public void complete(UserId owner, Asset analyzed) { store.complete(owner, analyzed); }
        }, brands, files, kinds, 1);
        stopper[0] = analysis;
        analysis.poll();
        analysis.close();
        verify(kinds, never()).analyzeWithFallback(any(), any(), any(), any(), any());
        assertThat(store.photos.get(photo.id()).needsAnalysis()).isTrue();
    }

    final PhotoAnalysis[] stopper = new PhotoAnalysis[1];

    @Test void invalidConcurrencyIsRejected() {
        for (int count : new int[]{0, 3}) assertThatThrownBy(() -> runner(count)).isInstanceOf(IllegalArgumentException.class);
    }

    class MemoryStore implements PhotoAnalysisStore {
        final ConcurrentHashMap<UUID, Asset> photos = new ConcurrentHashMap<>();
        public List<Pending> pending(int limit) {
            return photos.values().stream().filter(Asset::needsAnalysis).limit(limit).map(p -> new Pending(user, p.id())).toList();
        }
        public Optional<Asset> pendingPhoto(UserId owner, UUID id) { return Optional.ofNullable(photos.get(id)).filter(Asset::needsAnalysis); }
        public void complete(UserId owner, Asset analyzed) {
            photos.computeIfPresent(analyzed.id(), (id, current) -> current.analyzed(analyzed.kind(), analyzed.focus()));
        }
    }
}
