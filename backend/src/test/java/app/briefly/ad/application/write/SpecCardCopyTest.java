package app.briefly.ad.application.write;

import app.briefly.ad.domain.write.CopyNormalizer;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import app.briefly.ad.domain.Brief;
import app.briefly.ad.domain.CardCopy;
import app.briefly.ad.domain.CardRole;
import app.briefly.ad.domain.CopyResult;
import app.briefly.ad.domain.Genre;
import app.briefly.ad.domain.Goal;
import app.briefly.ad.domain.MixedLayout;
import app.briefly.ad.domain.SlotCopy;
import app.briefly.ad.domain.TemplateType;
import app.briefly.ad.domain.check.ComplianceRules;
import app.briefly.ad.domain.check.CopyValidator;
import app.briefly.ad.domain.look.Look;
import app.briefly.shared.domain.ProductSpecs;
import app.briefly.shared.domain.ProductSpecs.SpecLine;
import app.briefly.support.Samples;

/** 상세 카드: AI는 제목만 쓰고, 표 값을 보내도 버린다. 제목은 길이·법규 검사를 받는다. */
class SpecCardCopyTest {
	static final ProductSpecs SPECS = new ProductSpecs(List.of(new SpecLine("용량", "350ml"), new SpecLine("무게", "320g")));
	static final Brief BRIEF = Samples.createBrief(Samples.BRAND_ID, Samples.PRODUCT_ID, Goal.PURCHASE, TemplateType.MIXED, "보온 12시간", "fact_01",
			List.of("fact_01"), null, null, List.of(), Look.NONE, Genre.GOODS, null, null, MixedLayout.resolve(List.of("fact_01"), false, SPECS, null));

	static CopyResult copy(String specTitle) {
		var specs = BRIEF.specs();
		return new CopyResult(TemplateType.MIXED, IntStream.range(0, specs.size()).mapToObj(i -> {
			var spec = specs.get(i);
			if (spec.role() == CardRole.SPEC) return new CardCopy(i + 1, spec.role(), null, List.of(
					new SlotCopy("title", specTitle, List.of(), false),
					// AI가 표를 지어내 보낸 경우
					new SlotCopy("body", "용량 999ml · 무게 10g", List.of("fact_01"), false)));
			return new CardCopy(i + 1, spec.role(), null, spec.slots().stream()
					.map(s -> new SlotCopy(s.name(), i == 0 ? "온기로" : s.name().equals("title") ? "보온 12시간" : "자체 시험으로 확인했어요",
							s.claim() ? List.of("fact_01") : List.of(), false)).toList());
		}).toList(), "캡션", List.of());
	}

	@Test
	void specCardKeepsOnlyTitleSoTableComesFromProductSpecs() {
		assertThat(BRIEF.specs()).extracting(s -> s.role()).containsExactly(CardRole.COVER, CardRole.BENEFIT, CardRole.SPEC, CardRole.CTA);
		var normalized = CopyNormalizer.normalize(copy("꼼꼼히 살펴보세요"), BRIEF);
		var spec = normalized.cards().get(2);
		assertThat(spec.slots()).extracting(SlotCopy::name).containsExactly("title");
		assertThat(spec.text("title")).isEqualTo("꼼꼼히 살펴보세요");
		// 다른 카드의 칸은 그대로 둔다
		assertThat(normalized.cards().get(1).slots()).hasSize(2);
		assertThat(BRIEF.mixedLayout().specs()).isEqualTo(SPECS);
		assertThat(CopyValidator.validate(normalized, BRIEF, Samples.ctx())).noneMatch(p -> p.card() == 3);
	}

	@Test
	void specTitleIsCheckedForLengthAndCompliance() {
		var tooLong = CopyNormalizer.normalize(copy("가".repeat(19)), BRIEF);
		assertThat(CopyValidator.validate(tooLong, BRIEF, Samples.ctx())).anyMatch(p -> p.card() == 3 && "title".equals(p.slot()));
		var superlative = CopyNormalizer.normalize(copy("최고의 머그 사양"), BRIEF);
		assertThat(ComplianceRules.check(superlative, Samples.ctx(), Genre.GOODS)).anyMatch(p -> p.card() == 3 && "title".equals(p.slot()));
		assertThat(ComplianceRules.check(CopyNormalizer.normalize(copy("꼼꼼히 살펴보세요"), BRIEF), Samples.ctx(), Genre.GOODS))
				.noneMatch(p -> p.card() == 3);
	}
}
