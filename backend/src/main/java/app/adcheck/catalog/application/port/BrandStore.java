package app.adcheck.catalog.application.port;

import java.util.*;

import app.adcheck.catalog.domain.*;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.PhotoFocus;

/** 사용자별 카탈로그 저장소. */
public interface BrandStore {
	List<Brand> list(UserId user);
	Optional<Brand> find(UserId user, UUID id);
	UUID insert(UserId user, Brand b);
	boolean update(UserId user, UUID id, Brand b);
	void touch(UserId user, UUID brandId);
	void setLogo(UserId user, UUID brandId, UUID logoAssetId);
	Optional<Asset> asset(UserId user, UUID assetId);
	/** 제품 사진을 순서대로 (맨 앞이 대표) */
	List<Asset> productPhotos(UserId user, UUID productId);
	default UUID addAsset(UserId user, UUID brandId, UUID productId, Asset.Kind kind, String path, String contentType,
			String name) {
		return addAsset(user, brandId, productId, kind, path, contentType, name, null);
	}
	UUID addAsset(UserId user, UUID brandId, UUID productId, Asset.Kind kind, String path, String contentType,
			String name, PhotoFocus focus);
	/** 제품 줄을 잠그고 장수·기본 종류·맨 뒤 순서를 함께 정해 저장한다. kind가 없으면 분석 전이다. */
	UUID addProductPhoto(UserId user, UUID brandId, UUID productId, Asset.Kind kind, String path, String contentType, String name);
	boolean setAssetKind(UserId user, UUID assetId, Asset.Kind kind);
	/** 제품 위치를 아직 모르는 사진에만 저장한다 (이미 있으면 그대로) */
	void setAssetFocus(UserId user, UUID assetId, PhotoFocus focus);
	/** 제품 사진 순서 (맨 앞이 대표). photoIds는 그 제품의 사진 전부 */
	void reorderPhotos(UserId user, UUID productId, List<UUID> photoIds);
	boolean deleteAsset(UserId user, UUID assetId);
}
