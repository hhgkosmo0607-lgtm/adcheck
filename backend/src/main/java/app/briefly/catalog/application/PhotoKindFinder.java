package app.briefly.catalog.application;

import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import app.briefly.catalog.application.port.PhotoKindAi;
import app.briefly.catalog.domain.Asset;
import app.briefly.catalog.domain.ProductPhotos;
import app.briefly.shared.application.port.AiUsageStore;
import app.briefly.shared.domain.UserId;
import app.briefly.shared.domain.PhotoFocus;
import app.briefly.shared.domain.ai.AiUsageEntry.Outcome;

/**
 * 올린 사진의 종류를 정한다. 사용자는 종류를 고르지 않는다: AI가 사진을 한 번 보고 붙이고,
 * AI가 실패하거나 이상한 답을 하면 올리기는 그대로 성공시키고 기본 규칙(ProductPhotos.defaultKind)으로 붙인다.
 */
public class PhotoKindFinder {
	private static final Logger log = LoggerFactory.getLogger(PhotoKindFinder.class);
	private final PhotoKindAi ai;
	private final AiUsageStore usage;

	public PhotoKindFinder(PhotoKindAi ai, AiUsageStore usage) {
		this.ai = ai;
		this.usage = usage;
	}

	public record Found(Asset.Kind kind, PhotoFocus focus) {}

	public Asset.Kind find(UserId user, UUID productId, byte[] bytes, String contentType, List<Asset> existing) {
		return analyze(user, productId, bytes, contentType, existing).kind();
	}

	/** @param existing 그 제품에 이미 있는 사진 (기본 규칙에 쓴다) */
	public Found analyze(UserId user, UUID productId, byte[] bytes, String contentType, List<Asset> existing) {
		return analyzeWithFallback(user, productId, bytes, contentType, ProductPhotos.defaultKind(existing));
	}

	/** 뒤 분석 실패 때는 저장해 둔 기본 종류를 유지한다. */
	public Found analyzeWithFallback(UserId user, UUID productId, byte[] bytes, String contentType, Asset.Kind fallback) {
		try {
			var judged = ai.judge(bytes, contentType);
			usage.record(user, null, null, productId, judged.usages(), Outcome.SUCCEEDED);
			if (judged.kind().isPresent()) return new Found(judged.kind().get(), judged.focus());
			log.warn("사진 종류: AI 답을 알아듣지 못해 기본 규칙으로 붙입니다");
		} catch (PhotoKindAi.Failed e) {
			usage.record(user, null, null, productId, e.usages(), Outcome.FAILED);
			log.warn("사진 종류 붙이기 실패, 기본 규칙으로 붙입니다: {}", e.getMessage());
		} catch (RuntimeException e) {
			log.warn("사진 종류 붙이기 실패, 기본 규칙으로 붙입니다: {}", e.getMessage());
		}
		return new Found(fallback, null);
	}
}
