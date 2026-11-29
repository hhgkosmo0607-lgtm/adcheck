package app.adcheck.catalog.domain;

import java.util.UUID;

import app.adcheck.shared.domain.PhotoFocus;

/**
 * 업로드한 파일. 로고는 브랜드에(productId 없음), 사진은 제품에 묶인다.
 * 사진 종류(제품 단독 / 사용 장면 / 디테일)는 카드 틀이 카드마다 골라 쓰는 기준이다.
 */
public record Asset(UUID id, UUID brandId, UUID productId, Kind kind, String storagePath, String contentType,
		String originalName, PhotoFocus focus, AnalysisStatus analysisStatus) {

	public Asset(UUID id, UUID brandId, UUID productId, Kind kind, String storagePath, String contentType,
			String originalName) {
		this(id, brandId, productId, kind, storagePath, contentType, originalName, null);
	}

	public Asset(UUID id, UUID brandId, UUID productId, Kind kind, String storagePath, String contentType,
			String originalName, PhotoFocus focus) {
		this(id, brandId, productId, kind, storagePath, contentType, originalName, focus, AnalysisStatus.AI);
	}

	public enum AnalysisStatus { PENDING, AI, USER }

	public boolean needsAnalysis() { return analysisStatus == AnalysisStatus.PENDING; }

	/** 사용자가 고친 사진과 이미 끝난 사진은 AI 결과로 바꾸지 않는다. */
	public Asset analyzed(Kind foundKind, PhotoFocus foundFocus) {
		if (!needsAnalysis()) return this;
		return new Asset(id, brandId, productId, foundKind, storagePath, contentType, originalName, foundFocus, AnalysisStatus.AI);
	}

	public Asset withUserKind(Kind chosen) {
		return new Asset(id, brandId, productId, chosen, storagePath, contentType, originalName, focus, AnalysisStatus.USER);
	}

	public enum Kind {
		LOGO, PRODUCT, SCENE, DETAIL
	}
}
