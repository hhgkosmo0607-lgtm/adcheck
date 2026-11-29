package app.adcheck.catalog.application.port;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import app.adcheck.catalog.domain.ProductDocument;
import app.adcheck.shared.domain.UserId;

/** 자료 문서 저장소. 모든 조회·변경은 사용자 것만 본다. */
public interface DocumentStore {

	void insert(UserId user, ProductDocument document);

	Optional<ProductDocument> find(UserId user, UUID id);

	/** 제품의 문서 목록, 최신순. 문서에서 온 사실 수를 함께 센다 */
	List<ProductDocument> list(UserId user, UUID productId);

	/** 브랜드에 한꺼번에 올린 문서 목록, 최신순. 사실 수와 사실이 들어간 제품 수를 함께 센다 */
	List<ProductDocument> listForBrand(UserId user, UUID brandId);

	/** 상태·진행 단계·못 읽은 쪽 수·실패 문구를 다시 쓴다 */
	void save(UserId user, ProductDocument document);

	/** 문서와 그 문서에서 온 사실을 함께 지운다. @return 지웠으면 true */
	boolean delete(UserId user, UUID id);
}
