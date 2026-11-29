package app.adcheck.ad.adapter.out.ai;

import app.adcheck.support.Samples;

import static org.assertj.core.api.Assertions.*;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import app.adcheck.ad.domain.*;
import app.adcheck.ad.domain.context.*;
import app.adcheck.ad.domain.look.*;
import app.adcheck.platform.ai.LlmCall;
import tools.jackson.databind.json.JsonMapper;

/** [시험용] 자료로 조립된 여섯 방향·네 단계 전체를 고정 파일과 비교한다. */
class PromptV2Test {
	static Map<String, LlmCall> calls(CreativeChoice.Direction direction) {
		var id = new UUID(0, 1); var second = new UUID(0, 2); var date = java.time.LocalDate.of(2026, 10, 19);
		var material = switch (direction) {
			case COMPARISON -> new CreativeEvidence(new CreativeEvidence.Comparison("[시험용] 기준", "[시험용] 단위", date,
				List.of(new CreativeEvidence.Item(id, "p1_fact_01"), new CreativeEvidence.Item(second, "p2_fact_01")), true), null, null);
			case REVIEW -> new CreativeEvidence(null, new CreativeEvidence.Review(id,"[시험용] 후기 원문","https://example.com/test-review",true),null);
			case OFFER -> new CreativeEvidence(null,null,new CreativeEvidence.Offer(id,30000L,20000L,date,date.plusDays(1),"[시험용] 조건","https://example.com/test-offer","https://example.com/test-buy",true));
			default -> null;
		};
		var choice = new CreativeChoice("choice-v2", direction, Set.of(CreativeChoice.Preference.FLOW, CreativeChoice.Preference.SHORT_COPY), CreativeChoice.Layout.PHOTO_FIRST, material);
		var subject = direction == CreativeChoice.Direction.COMPARISON ? new AdSubject(AdSubject.Mode.PRODUCTS,null,null,List.of(id,second),List.of()) : null;
		var brief = Samples.createBrief(id,id,Goal.PURCHASE,TemplateType.PRODUCT_INTRO,"[시험용] 핵심",null,List.of(),"[시험용] 대상","[시험용] 말투",List.of(),new Look(null,null,null,null,null,null,null,choice),Genre.GOODS,6,subject);
		var brand = new AdBrand(id,"[시험용] 브랜드",null,null,AdBrand.Category.GENERAL,List.of(),null);
		var product = new AdProduct(id,id,"[시험용] 제품", "[시험용] 가격",null);
		var products = subject == null ? List.of(product) : List.of(product, new AdProduct(second,id,"[시험용] 둘째 제품","[시험용] 가격",null));
		var facts = subject == null ? List.of(new AdFact(id,"fact_01","[시험용] 사실","[시험용] 근거"))
				: List.of(new AdFact(id,"p1_fact_01","[시험용] 첫 사실","[시험용] 근거"),new AdFact(second,"p2_fact_01","[시험용] 둘째 사실","[시험용] 근거"));
		var ctx = CreativeMaterials.apply(new AdContext(brand,product,facts,List.of(),products),choice,subject,date);
		var p = new PromptAssembler("v2");
		return Map.of("plan",p.plan(brief,ctx),"copy",p.copy(brief,ctx,"[시험용] 기획",List.of()),
				"review",p.review(brief,ctx,"[시험용] 문안"),"design",p.design(brief,ctx,"[시험용] 카드",null,List.of(),List.of()));
	}
	@ParameterizedTest @EnumSource(CreativeChoice.Direction.class)
	void legacyDirectionTextStaysIdenticalForEveryStage(CreativeChoice.Direction direction) {
		var choice = new CreativeChoice("choice-v1",direction,Set.of(CreativeChoice.Preference.FLOW),CreativeChoice.Layout.COPY_FIRST);
		for (var stage : List.of(app.adcheck.shared.domain.ai.Stage.PLAN,app.adcheck.shared.domain.ai.Stage.COPY,app.adcheck.shared.domain.ai.Stage.REVIEW,app.adcheck.shared.domain.ai.Stage.DESIGN))
			assertThat(CreativeChoiceText.instructions(choice,stage)).isEqualTo(CreativeChoiceText.instructions(choice));
	}

	@org.junit.jupiter.api.Test
	void promptVersionIsSharedWithFactFinding() {
		var ctx = new AdContext(new AdBrand(new UUID(0,1),"[시험용]",null,null,AdBrand.Category.GENERAL,List.of(),null),null,List.of(),List.of());
		var v1 = new app.adcheck.catalog.adapter.out.ai.FactPrompts("v1").facts(ctx,null,List.of());
		var v2 = new app.adcheck.catalog.adapter.out.ai.FactPrompts().facts(ctx,null,List.of());
		assertThat(v2.system()).isEqualTo(v1.system());
		assertThatThrownBy(() -> new PromptAssembler("unknown")).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new app.adcheck.catalog.adapter.out.ai.FactPrompts("unknown")).isInstanceOf(IllegalArgumentException.class);
	}

	@ParameterizedTest @EnumSource(CreativeChoice.Direction.class)
	void assembledCallsMatchFixedFiles(CreativeChoice.Direction direction) throws Exception {
		var mapper = JsonMapper.builder().build();
		try (var in = getClass().getResourceAsStream("/prompts-golden-v2/" + direction.name().toLowerCase(java.util.Locale.ROOT) + ".json")) {
			assertThat(in).isNotNull();
			assertThat(mapper.readTree(mapper.writeValueAsString(calls(direction)))).isEqualTo(mapper.readTree(new String(in.readAllBytes(),StandardCharsets.UTF_8)));
		}
	}
}
