package app.briefly.catalog.domain;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

import app.briefly.shared.domain.error.BadRequestException;
import app.briefly.shared.domain.error.NotFoundException;

/**
 * 제품 사진 공통 규칙. 직접 올릴 때와 판매 링크에서 가져올 때 같이 쓴다.
 * 사진은 순서가 있고 맨 앞 사진이 대표(표지·목록 썸네일)다. 종류(PRODUCT·DETAIL·SCENE)는 카드에 맞는 사진을 고르는 참고값이다.
 */
public final class ProductPhotos {

	private ProductPhotos() {
	}

	/**
	 * 제품당 사진 수 한도. AI가 이 안에서 광고에 맞는 사진을 고르므로 사진 고르기에 보내는 수(PhotoPlanner.MAX_PHOTOS)와 같다.
	 * 캐러셀은 최대 10장이라 다 쓰지는 않는다 (docs/design/photos.md).
	 */
	public static final int MAX = 15;

	/** 사진을 adding장 더 넣을 수 있는지. 넘으면 남은 장수를 알려 준다 */
	public static void requireRoom(int existing, int adding) {
		if (existing + adding <= MAX) return;
		int left = Math.max(0, MAX - existing);
		throw new BadRequestException(left == 0 ? "제품 사진은 " + MAX + "장까지예요. 안 쓰는 사진을 빼고 올려 주세요"
				: "제품 사진은 " + MAX + "장까지예요. " + left + "장 더 올릴 수 있어요");
	}

	/** 대표 사진: 순서상 맨 앞 사진. 사진이 없으면 비어 있다 */
	public static Optional<Asset> cover(List<Asset> ordered) {
		return ordered.stream().filter(a -> a.kind() != Asset.Kind.LOGO).findFirst();
	}

	/**
	 * AI가 종류를 못 붙였을 때의 종류. 첫 사진(대표 자리)은 제품 전체, 그다음은 사용 장면과 디테일 중 적은 쪽.
	 * 기본값만으로도 카드 틀이 골고루 채워지게 한다.
	 */
	public static Asset.Kind defaultKind(List<Asset> existing) {
		if (existing.isEmpty()) return Asset.Kind.PRODUCT;
		Map<Asset.Kind, Long> count = existing.stream().collect(Collectors.groupingBy(Asset::kind, Collectors.counting()));
		return count.getOrDefault(Asset.Kind.SCENE, 0L) <= count.getOrDefault(Asset.Kind.DETAIL, 0L)
				? Asset.Kind.SCENE : Asset.Kind.DETAIL;
	}

	/** 순서 바꾸기는 그 제품의 사진 전부를 한 번씩 보내야 한다 (빠지거나 겹치거나 남의 사진이면 막는다) */
	public static void requireSameSet(List<Asset> existing, List<UUID> photoIds) {
		if (photoIds == null || photoIds.isEmpty()) throw new BadRequestException("사진 순서를 보내 주세요");
		if (new HashSet<>(photoIds).size() != photoIds.size()) throw new BadRequestException("같은 사진이 두 번 들어 있어요");
		var ids = existing.stream().map(Asset::id).collect(Collectors.toSet());
		if (!ids.containsAll(photoIds)) throw new NotFoundException("사진");
		if (photoIds.size() != ids.size()) throw new BadRequestException("이 제품의 사진을 모두 보내 주세요. 화면을 새로고침한 뒤 다시 옮겨 주세요");
	}
}
