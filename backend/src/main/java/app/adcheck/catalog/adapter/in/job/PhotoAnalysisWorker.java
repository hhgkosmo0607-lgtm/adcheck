package app.adcheck.catalog.adapter.in.job;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import app.adcheck.catalog.application.PhotoAnalysis;

/** 스케줄러는 대기 사진을 실행기에 넘기기만 한다. AI를 기다리며 광고 작업 줄을 막지 않는다. */
@Component
public class PhotoAnalysisWorker {
    private final PhotoAnalysis analysis;
    private final boolean enabled;
    public PhotoAnalysisWorker(PhotoAnalysis analysis,
            @Value("${adcheck.photo-analysis.enabled:${adcheck.worker.enabled:true}}") boolean enabled) {
        this.analysis = analysis;
        this.enabled = enabled;
    }
    @Scheduled(fixedDelayString = "${adcheck.photo-analysis.poll-interval:2s}", initialDelayString = "2s")
    public void poll() { if (enabled) analysis.poll(); }
}
