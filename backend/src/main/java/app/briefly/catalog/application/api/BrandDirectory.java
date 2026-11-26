package app.briefly.catalog.application.api;

import java.util.UUID;

import app.briefly.shared.domain.UserId;

/** 다른 모듈이 사용자 소유 브랜드인지 확인하는 공개 조회. */
public interface BrandDirectory {
	boolean belongsTo(UserId user, UUID brandId);
}
