package app.adcheck.ad.domain;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import app.adcheck.ad.domain.look.Look;

/**
 * 정규화 중인 브리프. 빈 항목은 null이고, questions에 한 번에 모아서 묻는다.
 * questions가 비면 complete()로 Brief를 만들 수 있다.
 *
 * @param autoFilled 서비스가 자동으로 채운 항목. 화면에 "(자동)"으로 표시한다.
 */
public record BriefDraft(
		UUID brandId,
		UUID productId,
		Goal goal,
		TemplateType template,
		String keyMessage,
		String keyFactId,
		List<String> evidence,
		String target,
		String tone,
		List<String> notes,
		Look look,
		Genre genre,
		Integer cardCount,
		Set<BriefField> autoFilled,
		List<BriefQuestion> questions,
		AdSubject subject,
		MixedLayout mixedLayout,
		CardAdjustment adjustment,
		List<String> factCodes) {

	public BriefDraft(UUID brandId, UUID productId, Goal goal, TemplateType template, String keyMessage, String keyFactId,
			List<String> evidence, String target, String tone, List<String> notes, Look look, Genre genre, Integer cardCount,
			Set<BriefField> autoFilled, List<BriefQuestion> questions, AdSubject subject, MixedLayout mixedLayout, CardAdjustment adjustment) {
		this(brandId, productId, goal, template, keyMessage, keyFactId, evidence, target, tone, notes, look, genre, cardCount,
				autoFilled, questions, subject, mixedLayout, adjustment, null);
	}

	public BriefDraft(UUID brandId, UUID productId, Goal goal, TemplateType template, String keyMessage, String keyFactId,
			List<String> evidence, String target, String tone, List<String> notes, Look look, Genre genre, Integer cardCount,
			Set<BriefField> autoFilled, List<BriefQuestion> questions, AdSubject subject, MixedLayout mixedLayout) {
		this(brandId, productId, goal, template, keyMessage, keyFactId, evidence, target, tone, notes, look, genre, cardCount,
				autoFilled, questions, subject, mixedLayout, null);
	}

	public BriefDraft(UUID brandId, UUID productId, Goal goal, TemplateType template, String keyMessage, String keyFactId,
			List<String> evidence, String target, String tone, List<String> notes, Look look, Genre genre, Integer cardCount,
			Set<BriefField> autoFilled, List<BriefQuestion> questions, AdSubject subject) {
		this(brandId, productId, goal, template, keyMessage, keyFactId, evidence, target, tone, notes, look, genre, cardCount,
				autoFilled, questions, subject, null);
	}

	public BriefDraft(UUID brandId, UUID productId, Goal goal, TemplateType template, String keyMessage, String keyFactId,
			List<String> evidence, String target, String tone, List<String> notes, Look look, Genre genre, Integer cardCount,
			Set<BriefField> autoFilled, List<BriefQuestion> questions) {
		this(brandId, productId, goal, template, keyMessage, keyFactId, evidence, target, tone, notes, look, genre, cardCount, autoFilled,
				questions, null);
	}

	public BriefDraft {
		evidence = evidence == null ? List.of() : List.copyOf(evidence);
		notes = notes == null ? List.of() : List.copyOf(notes);
		look = look == null ? Look.NONE : look;
		autoFilled = autoFilled == null || autoFilled.isEmpty() ? Set.of() : Set.copyOf(EnumSet.copyOf(autoFilled));
		questions = questions == null ? List.of() : List.copyOf(questions);
		factCodes = factCodes == null ? List.of() : List.copyOf(factCodes);
	}

	public static BriefDraft empty() {
		return new BriefDraft(null, null, null, null, null, null, List.of(), null, null, List.of(), Look.NONE, null, null, Set.of(), List.of());
	}

	public boolean isComplete() {
		return questions.isEmpty() && brandId != null && (productId != null || subject != null) && goal != null && template != null
				&& keyMessage != null && !evidence.isEmpty();
	}

	public Brief toBrief() {
		if (!isComplete()) throw new IllegalStateException("브리프가 아직 완성되지 않았습니다");
		return new Brief(brandId, productId, goal, template, keyMessage, keyFactId, evidence, target, tone, notes, look, genre,
				CardCount.clamp(template, cardCount), subject, mixedLayout, List.of(), adjustment, factCodes);
	}

	public Builder toBuilder() {
		return new Builder(this);
	}

	public static final class Builder {
		public UUID brandId;
		public UUID productId;
		public AdSubject subject;
		public Goal goal;
		public TemplateType template;
		public String keyMessage;
		public String keyFactId;
		public List<String> evidence;
		public String target;
		public String tone;
		public List<String> notes;
		public Look look = Look.NONE;
		public Genre genre;
		public Integer cardCount;
		public MixedLayout mixedLayout;
		public CardAdjustment adjustment;
		public List<String> factCodes;
		public final Set<BriefField> autoFilled = EnumSet.noneOf(BriefField.class);
		public final List<BriefQuestion> questions = new ArrayList<>();

		private Builder(BriefDraft d) {
			brandId = d.brandId;
			productId = d.productId;
			subject = d.subject;
			goal = d.goal;
			template = d.template;
			keyMessage = d.keyMessage;
			keyFactId = d.keyFactId;
			evidence = new ArrayList<>(d.evidence);
			target = d.target;
			tone = d.tone;
			notes = new ArrayList<>(d.notes);
			look = d.look;
			genre = d.genre;
			cardCount = d.cardCount;
			mixedLayout = d.mixedLayout;
			adjustment = d.adjustment;
			factCodes = d.factCodes;
			autoFilled.addAll(d.autoFilled);
		}

		public BriefDraft build() {
			return new BriefDraft(brandId, productId, goal, template, keyMessage, keyFactId, evidence, target, tone, notes, look, genre, cardCount,
					autoFilled, questions, subject, mixedLayout, adjustment, factCodes);
		}
	}
}
