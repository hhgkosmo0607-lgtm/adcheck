package app.adcheck.catalog.adapter.in.job;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;

import app.adcheck.catalog.application.PhotoAnalysis;

/** 서버가 꺼지기 시작하면 대기 사진을 더 꺼내 분석을 시작하지 않는다 (남은 사진은 다시 켠 서버가 DB에서 찾는다). */
class PhotoAnalysisWorkerTest {

	@Test
	void pollsWhileRunningAndStopsAfterShutdownStarts() {
		var analysis = mock(PhotoAnalysis.class);
		var worker = new PhotoAnalysisWorker(analysis, true);
		worker.poll();
		verify(analysis).poll();

		var stopping = mock(PhotoAnalysis.class);
		var stopped = new PhotoAnalysisWorker(stopping, true);
		stopped.stopTakingNewPhotos();
		stopped.poll();
		verify(stopping, never()).poll();
	}
}
