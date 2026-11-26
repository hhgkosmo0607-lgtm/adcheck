package app.briefly.catalog.application.port;

import java.util.*;

import app.briefly.catalog.domain.*;
import app.briefly.shared.domain.ProductSpecs;
import app.briefly.shared.domain.UserId;

/** 사용자별 카탈로그 저장소. */
public interface ProductStore {
	List<Product> list(UserId user, UUID brandId);
	boolean hide(UserId user, UUID id);
	Optional<Product> find(UserId user, UUID id);
	UUID insert(UserId user, UUID brandId, String name, String price, String salesUrl);
	boolean update(UserId user, UUID id, String name, String price, String salesUrl, String target);
	void setGenre(UserId user, UUID id, String genre);
	void setTarget(UserId user, UUID id, String target);
	boolean setSpecs(UserId user, UUID id, ProductSpecs specs);
	void touch(UserId user, UUID id);
	List<BrandFact> facts(UserId user, UUID productId);
	BrandFact addFact(UserId user, Product product, String content, String evidence);
	boolean updateFact(UserId user, UUID productId, UUID factId, String content, String evidence);
	boolean setFactEvidence(UserId user, UUID productId, String code, String evidence);
	boolean deleteFact(UserId user, UUID productId, UUID factId);
}
