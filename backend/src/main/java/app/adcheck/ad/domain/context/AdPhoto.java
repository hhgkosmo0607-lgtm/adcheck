package app.adcheck.ad.domain.context;

import java.util.UUID;

import app.adcheck.shared.domain.PhotoFocus;

/**
 * 업로드한 파일. 로고는 브랜드에(productId 없음), 사진은 제품에 묶인다.
 * 사진 종류(제품 단독 / 사용 장면 / 디테일)는 카드 틀이 카드마다 골라 쓰는 기준이다.
 */
public record AdPhoto(UUID id, UUID brandId, UUID productId, Kind kind, String storagePath, String contentType,
		String originalName, PhotoFocus focus, boolean needsAnalysis) {

	public AdPhoto(UUID id, UUID brandId, UUID productId, Kind kind, String storagePath, String contentType,
			String originalName, PhotoFocus focus) {
		this(id, brandId, productId, kind, storagePath, contentType, originalName, focus, false);
	}

	public AdPhoto(UUID id, UUID brandId, UUID productId, Kind kind, String storagePath, String contentType,
			String originalName) {
		this(id, brandId, productId, kind, storagePath, contentType, originalName, null);
	}

	public enum Kind {
		LOGO, PRODUCT, SCENE, DETAIL
	}
}
