package app.adcheck.catalog.application;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import app.adcheck.catalog.application.port.BrandStore;
import app.adcheck.catalog.application.port.PhotoAnalysisStore;
import app.adcheck.catalog.application.port.PhotoFiles;
import app.adcheck.catalog.domain.Asset;
import app.adcheck.shared.domain.TryLater;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.ai.AiCaller;

/**
 * 사진 분석 전용 실행기. 요청과 뒤 작업이 같은 사진을 기다리고, 같은 동시 개수 제한을 쓴다.
 * 여러 서버: 사진을 가져가면(claim) 표를 받고, 분석하는 동안 기한(LEASE)을 늘린다. 기한 안에는 다른 서버가 같은 사진을 가져가지 않고,
 * 결과 저장도 표가 맞을 때만 된다. 서버가 꺼지면 기한이 지난 뒤 다른 서버가 가져간다.
 */
public class PhotoAnalysis implements AutoCloseable {
    private static final Logger log = LoggerFactory.getLogger(PhotoAnalysis.class);
    /** 가져간 사진의 기한. 분석하는 동안 RENEW_EVERY마다 늘린다 */
    static final Duration LEASE = Duration.ofMinutes(2);
    static final Duration RENEW_EVERY = Duration.ofSeconds(30);
    /** 사진 분석을 기다리는 최대 시간 (이 서버 분석 + 다른 서버 분석). 넘으면 광고 작업을 미룬다 */
    static final Duration MAX_WAIT = Duration.ofMinutes(5);
    private final PhotoAnalysisStore store;
    private final BrandStore brands;
    private final PhotoFiles files;
    private final PhotoKindFinder kinds;
    private final int concurrency;
    private final ExecutorService executor;
    private final ScheduledExecutorService renewals = Executors.newSingleThreadScheduledExecutor(
            Thread.ofVirtual().name("photo-claim-renew").factory());
    private final Map<UUID, CompletableFuture<Void>> running = new HashMap<>();
    private volatile boolean stopping;
    private Duration lease = LEASE;
    private Duration renewEvery = RENEW_EVERY;
    /** 다른 서버가 분석 중인 사진을 기다리는 최대 시간과 확인 간격 */
    private Duration otherServerWait = Duration.ofMinutes(2);
    private Duration otherServerPoll = Duration.ofSeconds(1);
    private Duration maxWait = MAX_WAIT;

    public PhotoAnalysis(PhotoAnalysisStore store, BrandStore brands, PhotoFiles files, PhotoKindFinder kinds, int concurrency) {
        if (concurrency < 1 || concurrency > 2) throw new IllegalArgumentException("사진 분석 동시 개수는 1~2여야 합니다");
        this.store = store;
        this.brands = brands;
        this.files = files;
        this.kinds = kinds;
        this.concurrency = concurrency;
        this.executor = Executors.newFixedThreadPool(concurrency, Thread.ofPlatform().daemon().name("photo-analysis-", 0).factory());
    }

    /** 테스트용: 다른 서버가 분석 중인 사진을 기다리는 시간 */
    PhotoAnalysis waitingForOtherServers(Duration wait, Duration poll) {
        this.otherServerWait = wait;
        this.otherServerPoll = poll;
        return this;
    }

    /** 테스트용: 가져간 사진의 기한과 늘리는 간격, 이 서버 분석을 기다리는 최대 시간 */
    PhotoAnalysis leasing(Duration lease, Duration renewEvery, Duration maxWait) {
        this.lease = lease;
        this.renewEvery = renewEvery;
        this.maxWait = maxWait;
        return this;
    }

    /** DB가 작업 줄이다. 재시작하면 남아 있는 분석 전 사진을 다시 찾는다. 분석을 기다리지 않는다. */
    public synchronized void poll() {
        if (stopping || running.size() >= concurrency) return;
        for (var photo : store.pending(concurrency, lease)) {
            if (stopping) return; // DB를 읽는 사이에 종료가 시작됐다. 사진은 대기로 남는다
            analyze(photo.user(), photo.photoId());
        }
    }

    /** 종료가 시작되면 대기 사진을 더 꺼내지 않는다 (요청이 기다리는 분석은 그대로 받는다) */
    public void stopPolling() {
        stopping = true;
    }

    /**
     * 이 제품의 분석 전 사진을 분석하고 기다린다. 다른 서버가 분석 중인 사진은 끝날 때까지 기다린다 (최대 otherServerWait).
     * 그래도 끝나지 않은 사진이 있으면 TryLater: 광고 작업은 실패로 세지 않고 잠시 뒤 다시 한다 (분석 전 사진으로 만들지 않는다).
     */
    public void finishPending(UserId user, UUID productId) {
        var ids = brands.productPhotos(user, productId).stream().filter(Asset::needsAnalysis).map(Asset::id).toList();
        if (!awaitAll(user, ids)) throw new TryLater("사진 분석이 아직 끝나지 않았습니다", Duration.ofMinutes(1));
    }

    /** 사진 하나를 분석하고(다른 서버가 분석 중이면 기다리고) 끝났으면 true. 끝나지 않았으면 false (기다림은 정해진 시간까지) */
    public boolean await(UserId user, UUID photoId) {
        return awaitAll(user, List.of(photoId));
    }

    private boolean awaitAll(UserId user, List<UUID> ids) {
        var jobs = ids.stream().map(id -> analyze(user, id)).toList();
        try {
            CompletableFuture.allOf(jobs.toArray(CompletableFuture[]::new)).get(maxWait.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            return false;
        } catch (ExecutionException e) {
            log.warn("사진 분석 실행이 멈춤", e.getCause()); // 남은 사진은 아래에서 분석 전인지 다시 본다
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
        long until = System.nanoTime() + otherServerWait.toNanos();
        while (ids.stream().anyMatch(id -> store.pendingPhoto(user, id).isPresent())) {
            if (System.nanoTime() >= until) return false;
            try {
                Thread.sleep(otherServerPoll);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return true;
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
                } catch (Throwable e) {
                    // Error(메모리 부족 등)도 기다리는 쪽에 알린다. 알리지 않으면 기다리는 작업이 끝없이 기다린다
                    result.completeExceptionally(e);
                    if (e instanceof Error error) throw error;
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
        // 가져가기: 이미 분석했거나 다른 서버가 분석 중이면 빈 값 (같은 사진을 두 서버가 함께 분석하지 않는다)
        var claimed = store.claim(user, photoId, lease);
        if (claimed.isEmpty()) return;
        var photo = claimed.get().photo();
        UUID token = claimed.get().token();
        // 늘리기는 사진마다 따로 띄운다: 한 사진의 UPDATE가 잠금에 막혀도 다른 사진의 기한은 계속 늘린다.
        // 같은 사진의 늘리기가 아직 끝나지 않았으면 이번 차례는 건너뛴다 (막힌 동안 스레드가 쌓이지 않는다)
        var inFlight = new AtomicBoolean();
        var renewing = renewals.scheduleWithFixedDelay(() -> {
            if (!inFlight.compareAndSet(false, true)) return;
            Thread.ofVirtual().name("photo-claim-renew-" + photoId).start(() -> {
                try {
                    renew(user, photoId, token);
                } finally {
                    inFlight.set(false);
                }
            });
        }, renewEvery.toMillis(), renewEvery.toMillis(), TimeUnit.MILLISECONDS);
        try {
            var found = new PhotoKindFinder.Found(photo.kind(), photo.focus());
            try {
                found = kinds.analyzeWithFallback(user, photo.productId(), files.read(photo.storagePath()), photo.contentType(), photo.kind());
            } catch (RuntimeException e) {
                // 파일 읽기에 실패해도 분석을 끝내 기본 종류를 유지한다. 외부 오류 내용은 기록하지 않는다.
                log.warn("사진 분석 실패, 기본 종류를 유지합니다 id={}", photoId);
            }
            if (!store.complete(user, photo.analyzed(found.kind(), found.focus()), token))
                log.warn("기한이 지나 다른 서버가 가져간 사진이라 결과를 저장하지 않음 id={}", photoId);
        } finally {
            renewing.cancel(false);
        }
    }

    private void renew(UserId user, UUID photoId, UUID token) {
        try {
            store.renew(user, photoId, token);
        } catch (RuntimeException e) {
            log.warn("사진 분석 기한을 늘리지 못함 id={}", photoId, e);
        }
    }

    @Override public void close() {
        executor.shutdownNow();
        renewals.shutdownNow();
    }
}
