package app.adcheck.ad.domain.context;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import app.adcheck.ad.domain.AdSubject;
import app.adcheck.ad.domain.look.CreativeChoice;
import app.adcheck.ad.domain.look.Look;
import app.adcheck.ad.domain.look.CreativeEvidence;
import app.adcheck.shared.domain.error.BadRequestException;

/** 방향을 확인하고 자료 종류에 맞는 객체를 한 곳에서 고른다. */
public final class CreativeMaterials {
	private CreativeMaterials() { }

	public static Optional<CreativeMaterial> material(CreativeChoice choice) {
		if (choice == null) return Optional.empty();
		choice.materialProblem().ifPresent(message -> { throw new BadRequestException(message); });
		if (choice.evidence() == null) return Optional.empty();
		return Optional.of(switch (choice.evidence().material()) {
			case CreativeEvidence.Comparison c -> new ComparisonMaterial(c);
			case CreativeEvidence.Review r -> new ReviewMaterial(r);
			case CreativeEvidence.Offer o -> new OfferMaterial(o, choice.usesCardFlow());
		});
	}

    public static AdContext applyLookForNew(AdContext ctx, Look look, AdSubject subject, LocalDate today) {
        var applied = applyLook(ctx, look, subject, today);
        if (look.extras() != null) look.extras().materials().forEach(m -> m.checkForNew(today));
        material(look.creativeChoice()).ifPresent(m -> m.checkForNew(today));
        return applied;
    }
    public static AdContext applyLook(AdContext ctx, Look look, AdSubject subject, LocalDate today) {
        ctx = apply(ctx, look.creativeChoice(), subject, today);
        if (look.extras() != null) for (var m : look.extras().materials()) ctx = m.apply(ctx, subject, today);
        return ctx;
    }

	/** 새 요청·생성에서만 혜택 종료일을 확인한다. */
	public static AdContext applyForNew(AdContext ctx, CreativeChoice choice, AdSubject subject, LocalDate today) {
		var applied = apply(ctx, choice, subject, today);
		material(choice).ifPresent(m -> m.checkForNew(today));
		return applied;
	}

	/** 기존 광고는 종료일과 관계없이 제품·사실 번호·근거를 대조한다. */
	public static AdContext apply(AdContext ctx, CreativeChoice choice, AdSubject subject, LocalDate today) {
		if (choice == null) return ctx;
		if (subject != null && subject.mode() == AdSubject.Mode.TOPIC && !choice.direction().allowsTopic())
			throw new BadRequestException("비교·후기·혜택형은 제품 소개에서 골라주세요");
		return material(choice).map(m -> m.apply(ctx, subject, today)).orElse(ctx);
	}

	/** 프롬프트와 자동 검사가 같은 필수 표시를 쓴다. */
	public static List<String> requiredCaption(CreativeChoice choice) {
		return material(choice).map(m -> m.requiredText()).orElse(List.of());
	}
}
