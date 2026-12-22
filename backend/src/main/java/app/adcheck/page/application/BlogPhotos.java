package app.adcheck.page.application;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

import app.adcheck.page.application.port.StockPhotos;
import app.adcheck.page.domain.PageDraft;
import app.adcheck.page.domain.Section;
import app.adcheck.page.domain.StockPhoto;

/** AI가 고른 장면만 검색한다. 자유 입력·제품 정보·본문은 사진 제공자에게 보내지 않는다. */
public final class BlogPhotos {
	public static final List<String> SCENES = List.of("morning sunlight", "sunlit forest", "quiet beach", "misty mountains",
			"ocean waves", "autumn forest", "green meadow", "summer sky", "sunset clouds", "rainy window",
			"spring garden", "snowy landscape", "evening lake", "forest path", "sunlit room", "empty park",
			// 사람·로고 없는 생활 장면. 제품 대신이 아니라 쓰는 자리·분위기만 보여 준다
			"breakfast table", "coffee on table", "cozy living room", "kitchen counter", "wooden desk", "cafe interior",
			"picnic blanket", "city street at night", "bookshelf", "fresh vegetables", "bakery shelf", "travel suitcase",
			"flowers in vase", "white bedding", "camping tent", "bathroom shelf");

	private final StockPhotos photos;

	public BlogPhotos(StockPhotos photos) {
		this.photos = photos;
	}

	public static String scene(String query, String brand, String product) {
		if (query == null) return null;
		String normalized = query.strip().toLowerCase(Locale.ROOT);
		if (!SCENES.contains(normalized)) return null;
		for (String name : new String[] { brand, product }) {
			if (name != null && !name.isBlank() && normalized.contains(name.strip().toLowerCase(Locale.ROOT))) return null;
		}
		return normalized;
	}

	public PageDraft fill(PageDraft draft) {
		var used = usedIds(draft);
		// 지시문의 본문 최대 네 구역 + 맺음. 잘못된 긴 응답으로 검색이 폭증하지 않게 한다.
		int searches = 0;
		for (int i = 1; i < draft.sections().size() && searches < 5; i++) {
			var section = draft.sections().get(i);
			if (section.stockPhoto() != null || !eligible(section)) continue;
			searches++;
			var next = pick(section, used);
			if (next.isPresent()) draft = draft.withSection(i, section.withStock(next.get()));
		}
		return draft;
	}

	public Optional<StockPhoto> another(PageDraft draft, int index) {
		return draft.section(index).filter(s -> index > 0 && s.stockPhoto() != null && eligible(s))
				.flatMap(s -> pick(s, usedIds(draft)));
	}

	private static boolean eligible(Section section) {
		return section.photoId() == null && section.kind().allowsStock() && section.sceneQuery() != null
				&& SCENES.contains(section.sceneQuery());
	}

	private Optional<StockPhoto> pick(Section section, Set<String> used) {
		var candidates = photos.search(section.sceneQuery());
		// 다시 고를 때 같은 두 사진만 번갈아 나오지 않도록 현재 사진 뒤부터 한 바퀴 본다.
		int start = section.stockPhoto() == null ? 0 : candidates.indexOf(section.stockPhoto()) + 1;
		for (int i = 0; i < candidates.size(); i++) {
			var photo = candidates.get((start + i) % candidates.size());
			if (used.add(photo.providerPhotoId())) return Optional.of(photo);
		}
		return Optional.empty();
	}

	private static Set<String> usedIds(PageDraft draft) {
		var ids = new HashSet<String>();
		for (var s : draft.sections()) if (s.stockPhoto() != null) ids.add(s.stockPhoto().providerPhotoId());
		return ids;
	}
}
