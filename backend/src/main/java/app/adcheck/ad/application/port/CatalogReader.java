package app.adcheck.ad.application.port;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import app.adcheck.ad.domain.context.AdBrand;
import app.adcheck.ad.domain.context.AdMaterial;
import app.adcheck.ad.domain.context.AdFact;
import app.adcheck.ad.domain.AdSubject;
import app.adcheck.ad.domain.context.AdContext;
import app.adcheck.ad.domain.context.AdMaterials;
import app.adcheck.ad.domain.context.AdProduct;
import app.adcheck.ad.domain.context.RetiredFact;
import app.adcheck.shared.domain.UserId;

/** 광고에 필요한 브랜드·제품·장점과 재료 묶음을 읽는다. */
public interface CatalogReader {

	AdContext context(UserId user, UUID productId);

	/** 광고 구성은 도메인에 맡기고 원본 재료만 읽는다. */
	default AdContext context(UserId user, UUID brandId, UUID productId, AdSubject subject) {
		if (subject == null) return context(user, productId);
		return materials(user, brandId, subject.productIds(),
				subject.mode() == AdSubject.Mode.TOPIC ? subject.photoIds() : List.of()).assemble(subject);
	}

	AdMaterials materials(UserId user, UUID brandId, List<UUID> productIds, List<UUID> photoIds);

    /** 뒤에서 아직 분석 중인 제품 사진을 마저 분석한다 (광고 제작 작업이 시작할 때만, 기다림). 화면 요청에서는 부르지 않는다 */
    default void finishPhotoAnalysis(UserId user, List<UUID> productIds) { }

    /** 그 제품들의 아직 분석 전인 사진 (기다리는 사이 새로 올린 사진 등). 광고 제작은 이 사진을 쓰지 않는다 */
    default Set<UUID> unanalyzedPhotos(UserId user, List<UUID> productIds) { return Set.of(); }

    /** 광고 한 편의 참고 재료. 수집 실패는 빈 목록으로 돌려준다. */
    default List<AdMaterial> advertisingMaterials(UserId user, UUID requestId, AdContext context) { return List.of(); }

	Optional<AdProduct> findProduct(UserId user, UUID productId);

	Optional<AdBrand> findBrand(UserId user, UUID brandId);

	/** 글에 쓸 수 있는 확정 사실만 */
	List<AdFact> facts(UserId user, UUID productId);

	/** 새 값으로 바뀐 이전 값들과 대신 쓰는 지금 사실. 글 검수(page)가 이전 값이 글에 남았는지 볼 때 쓴다 */
	default List<RetiredFact> retiredFacts(UserId user, UUID productId) { return List.of(); }
}
