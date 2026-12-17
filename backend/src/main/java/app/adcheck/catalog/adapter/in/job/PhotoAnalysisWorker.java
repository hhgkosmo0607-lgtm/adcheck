package app.adcheck.catalog.adapter.in.job;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import app.adcheck.catalog.application.PhotoAnalysis;

/** 스케줄러는 대기 사진을 실행기에 넘기기만 한다. AI를 기다리며 광고 작업 줄을 막지 않는다. */
@Component
public class PhotoAnalysisWorker {
    private final PhotoAnalysis analysis;
    private final boolean enabled;
    /** 종료 신호를 받으면 대기 사진을 더 꺼내지 않는다. 하던 분석은 실행기를 닫을 때 끊기고, 사진은 대기로 남아 다음에 다시 분석한다 */
    private volatile boolean stopping;
    public PhotoAnalysisWorker(PhotoAnalysis analysis,
            @Value("${adcheck.photo-analysis.enabled:${adcheck.worker.enabled:true}}") boolean enabled) {
        this.analysis = analysis;
        this.enabled = enabled;
    }
    @Scheduled(fixedDelayString = "${adcheck.photo-analysis.poll-interval:2s}", initialDelayString = "2s")
    public void poll() { if (enabled && !stopping) analysis.poll(); }

    @EventListener(ContextClosedEvent.class)
    public void stopTakingNewPhotos() {
        stopping = true;
        analysis.stopPolling();
    }
}
