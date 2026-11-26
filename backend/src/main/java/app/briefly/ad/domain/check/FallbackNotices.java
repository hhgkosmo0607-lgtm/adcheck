package app.briefly.ad.domain.check;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import app.briefly.ad.domain.CopyNotice;
import app.briefly.ad.domain.CopyResult;

/** 완료 작업의 안내를 합치고 카드 삭제 뒤 번호와 현재 문장을 맞춘다. */
final class FallbackNotices {
	private record Place(CopyNotice.Kind kind, int card, String slot) {}
	private final Map<Place, String> notices = new LinkedHashMap<>();

	FallbackNotices(List<CopyNotice> earlier) {
		earlier.forEach(n -> notices.put(new Place(n.kind(), n.card(),
				n.kind() == CopyNotice.Kind.DROPPED ? "dropped:" + n.message() : n.slot()), n.message()));
	}

	void add(CopyNotice.Kind kind, int card, String slot, String message) {
		notices.put(new Place(kind, card, slot), message);
	}

	void drop(int n, String fact, String name) {
		var shifted = new LinkedHashMap<Place, String>();
		notices.forEach((place, message) -> {
			if (place.card() == n) return;
			shifted.put(place.card() > n ? new Place(place.kind(), place.card() - 1, place.slot()) : place, message);
		});
		notices.clear();
		notices.putAll(shifted);
		notices.put(new Place(CopyNotice.Kind.DROPPED, 0, "dropped:" + fact),
				"특징 카드 '" + name + "'를 뺐어요. AI가 다른 카드와 겹치지 않게 쓰지 못해 장수를 줄였어요");
	}

	/** 안내마다 지금 남은 글을 붙인다. 사용자가 그 칸을 고치면 다음 버전에서 안내를 거둔다 */
	List<CopyNotice> forCopy(CopyResult copy) {
		var out = new ArrayList<CopyNotice>();
		notices.forEach((place, message) -> {
			if (place.kind() == CopyNotice.Kind.DROPPED) {
				out.add(new CopyNotice(place.kind(), 0, null, null, message));
				return;
			}
			String text = place.card() > 0 ? copy.cards().get(place.card() - 1).text(place.slot())
					: "hashtags".equals(place.slot()) ? String.join(" ", copy.hashtags()) : copy.caption();
			out.add(new CopyNotice(place.kind(), place.card(), place.slot(), text, message));
		});
		return List.copyOf(out);
	}
}
