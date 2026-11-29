package app.adcheck.ad.domain.look;

import java.util.Optional;
import java.util.Set;

/** 이번 광고의 예시와 좋은 특징. 브랜드 기본값으로 기억하지 않고 브리프에만 보관한다. */
public record CreativeChoice(String version, Direction direction, Set<Preference> preferences, Layout layout, CreativeEvidence evidence) {
	public static final int REVIEW_QUOTE_MAX = 120;
	public static final int COMPARISON_CRITERION_MAX = 30;
	public static final int COMPARISON_UNIT_MAX = 20;
	public static final String VERSION = "choice-v2";
	public static final String LEGACY_VERSION = "choice-v1";

	public boolean usesCardFlow() { return VERSION.equals(version); }

	public CreativeChoice(String version, Direction direction, Set<Preference> preferences, Layout layout) {
		this(version, direction, preferences, layout, null);
	}

	public CreativeChoice {
		if (version == null) version = VERSION;
		if (!VERSION.equals(version) && !LEGACY_VERSION.equals(version)) throw new IllegalArgumentException("광고 예시 버전을 다시 선택해주세요");
		if (direction == null || layout == null) throw new IllegalArgumentException("광고 예시와 배치를 골라주세요");
		preferences = preferences == null ? Set.of() : Set.copyOf(preferences);
		if (preferences.isEmpty()) throw new IllegalArgumentException("마음에 드는 특징을 하나 이상 골라주세요");
	}

	/** 요청을 저장하기 전에 자료 종류와 카드에 실을 원문 길이를 검사한다. */
	public Optional<String> materialProblem() {
		var problem = direction.materialProblem(evidence);
		if (problem.isPresent()) return problem;
		if (usesCardFlow() && direction == Direction.REVIEW && evidence.review().quote().length() > REVIEW_QUOTE_MAX)
			return Optional.of("카드에 그대로 싣는 후기는 " + REVIEW_QUOTE_MAX + "자까지예요. 더 짧은 후기를 골라주세요");
		if (usesCardFlow() && direction == Direction.COMPARISON &&
				(evidence.comparison().criterion().length() > COMPARISON_CRITERION_MAX || evidence.comparison().unit().length() > COMPARISON_UNIT_MAX))
			return Optional.of("카드에 싣는 비교 기준은 " + COMPARISON_CRITERION_MAX + "자, 단위는 " + COMPARISON_UNIT_MAX + "자까지예요");
		return Optional.empty();
	}

	public enum Direction {
		PHOTO(null, false, null), FEATURE(null, false, null), LIFESTYLE(null, true, null),
		COMPARISON(CreativeEvidence.Comparison.class, false, "공통 기준·단위·기준일과 제품별 비교 특징을 골라주세요"),
		REVIEW(CreativeEvidence.Review.class, false, "실제 후기 원문·출처와 광고 사용 확인이 필요해요"),
		OFFER(CreativeEvidence.Offer.class, false, "혜택 가격·기간·조건·출처와 실제 판매 조건 확인이 필요해요");

		private final Class<? extends CreativeEvidence.Material> materialType;
		private final boolean sceneRequired;
		private final String missingMaterial;

		Direction(Class<? extends CreativeEvidence.Material> materialType, boolean sceneRequired, String missingMaterial) {
			this.materialType = materialType;
			this.sceneRequired = sceneRequired;
			this.missingMaterial = missingMaterial;
		}

		public boolean allowsTopic() { return materialType == null; }
		public boolean requiresScene() { return sceneRequired; }
		public Optional<String> materialProblem(CreativeEvidence evidence) {
			if (materialType == null) return evidence == null ? Optional.empty() : Optional.of("고른 광고 방향에 맞는 자료만 보내주세요");
			return evidence != null && materialType.isInstance(evidence.material()) ? Optional.empty() : Optional.of(missingMaterial);
		}
	}
	public enum Preference { BIG_PHOTO, SHORT_COPY, COLOR, FLOW, TONE }
	public enum Layout { PHOTO_FIRST, COPY_FIRST }

	public Optional<String> photoProblem(long photos, long scenes) {
		if (photos == 0) return Optional.of("고른 광고 예시를 만들려면 제품 사진을 올려주세요");
		if (direction.requiresScene() && scenes == 0)
			return Optional.of("생활 장면형은 실제 사용 장면 사진을 올리고 사진 종류를 사용 장면으로 표시해주세요");
		return Optional.empty();
	}

	public double photoMin() {
		return layout == Layout.PHOTO_FIRST ? (preferences.contains(Preference.BIG_PHOTO) ? 0.70 : 0.62) : 0.45;
	}
}
