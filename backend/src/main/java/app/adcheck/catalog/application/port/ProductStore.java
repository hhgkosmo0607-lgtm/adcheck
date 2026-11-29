package app.adcheck.catalog.application.port;

import java.util.*;

import app.adcheck.catalog.domain.*;
import app.adcheck.shared.domain.ProductSpecs;
import app.adcheck.shared.domain.UserId;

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
	/** 제품의 사실 전부 (확정·확정 대기·이전 값). 글에 쓸 것은 호출한 쪽이 확정만 고른다 */
	List<BrandFact> facts(UserId user, UUID productId);
	default BrandFact addFact(UserId user, Product product, String content, String evidence) {
		return addFact(user, product, BrandFact.confirmedDraft(content, evidence, null), null);
	}
	/** 번호를 매겨 저장한다. draft의 상태·출처를 그대로 쓴다. @param documentId 문서에서 뽑은 사실이면 그 문서, 아니면 null */
	BrandFact addFact(UserId user, Product product, BrandFact draft, UUID documentId);
	/** 사실이 속한 제품. 남의 사실·없는 사실이면 비어 있다 */
	Optional<UUID> factProduct(UserId user, UUID factId);
	/** 사실의 상태와 대신한 사실 표시만 바꾼다 */
	void saveFactState(UserId user, BrandFact fact);
	boolean updateFact(UserId user, UUID productId, UUID factId, String content, String evidence);
	boolean setFactEvidence(UserId user, UUID productId, String code, String evidence);
	boolean deleteFact(UserId user, UUID productId, UUID factId);
}
