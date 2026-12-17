package app.adcheck.catalog.application;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import app.adcheck.catalog.application.port.BrandStore;
import app.adcheck.catalog.application.port.PhotoAnalysisStore;
import app.adcheck.catalog.application.port.PhotoFiles;
import app.adcheck.catalog.domain.Asset;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.ai.AiCaller;

/** 사진 분석 전용 실행기. 요청과 뒤 작업이 같은 사진을 기다리고, 같은 동시 개수 제한을 쓴다. */
public class PhotoAnalysis implements AutoCloseable {
    private static final Logger log = LoggerFactory.getLogger(PhotoAnalysis.class);
    private final PhotoAnalysisStore store;
    private final BrandStore brands;
    private final PhotoFiles files;
    private final PhotoKindFinder kinds;
    private final int concurrency;
    private final ExecutorService executor;
    private final Map<UUID, CompletableFuture<Void>> running = new HashMap<>();
    private volatile boolean stopping;

    public PhotoAnalysis(PhotoAnalysisStore store, BrandStore brands, PhotoFiles files, PhotoKindFinder kinds, int concurrency) {
        if (concurrency < 1 || concurrency > 2) throw new IllegalArgumentException("사진 분석 동시 개수는 1~2여야 합니다");
        this.store = store;
        this.brands = brands;
        this.files = files;
        this.kinds = kinds;
        this.concurrency = concurrency;
        this.executor = Executors.newFixedThreadPool(concurrency, Thread.ofPlatform().daemon().name("photo-analysis-", 0).factory());
    }

    /** DB가 작업 줄이다. 재시작하면 남아 있는 분석 전 사진을 다시 찾는다. 분석을 기다리지 않는다. */
    public synchronized void poll() {
        if (stopping || running.size() >= concurrency) return;
        for (var photo : store.pending(concurrency)) {
            if (stopping) return; // DB를 읽는 사이에 종료가 시작됐다. 사진은 대기로 남는다
            analyze(photo.user(), photo.photoId());
        }
    }

    /** 종료가 시작되면 대기 사진을 더 꺼내지 않는다 (요청이 기다리는 분석은 그대로 받는다) */
    public void stopPolling() {
        stopping = true;
    }

    public void finishPending(UserId user, UUID productId) {
        var jobs = brands.productPhotos(user, productId).stream().filter(Asset::needsAnalysis)
                .map(a -> analyze(user, a.id())).toList();
        CompletableFuture.allOf(jobs.toArray(CompletableFuture[]::new)).join();
    }

    public synchronized CompletableFuture<Void> analyze(UserId user, UUID photoId) {
        var existing = running.get(photoId);
        if (existing != null) return existing;
        var result = new CompletableFuture<Void>();
        running.put(photoId, result);
        try {
            executor.execute(() -> {
                try {
                    ScopedValue.where(AiCaller.USER, user).run(() -> run(user, photoId));
                    result.complete(null);
                } catch (RuntimeException e) {
                    result.completeExceptionally(e);
                } finally {
                    synchronized (this) { running.remove(photoId); }
                }
            });
        } catch (RuntimeException e) {
            running.remove(photoId);
            result.completeExceptionally(e);
        }
        return result;
    }

    private void run(UserId user, UUID photoId) {
        var pending = store.pendingPhoto(user, photoId);
        if (pending.isEmpty()) return;
        var photo = pending.get();
        var found = new PhotoKindFinder.Found(photo.kind(), photo.focus());
        try {
            found = kinds.analyzeWithFallback(user, photo.productId(), files.read(photo.storagePath()), photo.contentType(), photo.kind());
        } catch (RuntimeException e) {
            // 파일 읽기에 실패해도 분석을 끝내 기본 종류를 유지한다. 외부 오류 내용은 기록하지 않는다.
            log.warn("사진 분석 실패, 기본 종류를 유지합니다 id={}", photoId);
        }
        store.complete(user, photo.analyzed(found.kind(), found.focus()));
    }

    @Override public void close() { executor.shutdownNow(); }
}
