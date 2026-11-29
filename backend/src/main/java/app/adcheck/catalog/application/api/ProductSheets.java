package app.adcheck.catalog.application.api;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import app.adcheck.shared.domain.UserId;

/**
 * 다른 모듈(page)이 제품 재료를 읽는 공개 조회. 인스타 광고(ad)의 포트와 따로 두어, 글 모듈이 광고 모듈을 모르게 한다.
 */
public interface ProductSheets {

	/** 제품 재료. 남의 제품·없는 제품이면 NotFoundException */
	ProductSheet sheet(UserId user, UUID productId);

	/** 제품이 이 사용자 것인지 */
	boolean exists(UserId user, UUID productId);

	/** 새 값으로 바뀐 이전 값들과 대신 쓰는 지금 사실. 글에 이전 값이 남았는지 볼 때 쓴다 */
	List<ProductSheet.RetiredFact> retiredFacts(UserId user, UUID productId);

	/** 브랜드 대표 색. 브랜드가 없거나 색을 정하지 않았으면 빈 값 */
	Optional<String> brandColor(UserId user, UUID brandId);
}
