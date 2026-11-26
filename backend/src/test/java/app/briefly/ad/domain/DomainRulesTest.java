package app.briefly.ad.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import app.briefly.ad.domain.context.AdFact;
import app.briefly.ad.domain.context.AdMaterials;
import app.briefly.ad.domain.context.AdPhoto;
import app.briefly.ad.domain.context.AdProduct;
import app.briefly.ad.domain.write.CopyEdit;
import app.briefly.support.Samples;

/** 옮긴 규칙의 경계·문구·원본 보존을 확인한다. */
class DomainRulesTest {
	private static final String PRODUCTS = "제품은 중복 없이 최대 8개까지 골라주세요";
	private static final String TOPIC = "주제(200자 이내)와 꼭 넣을 내용·자료(3000자 이내)를 적어주세요";

	@Test
	void productBoundsAndDuplicates() {
		assertThat(subject(AdSubject.Mode.PRODUCTS, 8, 0, null, null).validate()).isEmpty();
		assertThat(subject(AdSubject.Mode.PRODUCTS, 9, 0, null, null).validate()).contains(PRODUCTS);
		UUID id = UUID.randomUUID();
		assertThat(new AdSubject(null, null, null, List.of(id, id), null).validate()).contains(PRODUCTS);
		assertThat(new AdSubject(null, null, null, null, null).validate()).contains("제품을 하나 이상 골라주세요");
	}

	@Test
	void topicProductsAndPhotosHaveInclusiveBounds() {
		assertThat(subject(AdSubject.Mode.TOPIC, 7, 15, "주제", "자료").validate()).isEmpty();
		assertThat(subject(AdSubject.Mode.TOPIC, 8, 15, "주제", "자료").validate())
				.contains("주제 정보글에 연결할 관련 제품은 7개까지 골라주세요");
		assertThat(subject(AdSubject.Mode.TOPIC, 0, 16, "주제", "자료").validate())
				.contains("주제 사진은 최대 15장까지 올려주세요");
		assertThat(subject(AdSubject.Mode.TOPIC, 9, 16, null, null).validate()).contains(PRODUCTS);
	}

	@Test
	void topicAndContentLengthsKeepOriginalMessage() {
		assertThat(subject(AdSubject.Mode.TOPIC, 0, 0, "가".repeat(200), "나".repeat(3000)).validate()).isEmpty();
		for (String topic : Arrays.asList(null, "", "  ", "가".repeat(201)))
			assertThat(subject(AdSubject.Mode.TOPIC, 0, 0, topic, "자료").validate()).contains(TOPIC);
		for (String content : Arrays.asList(null, "", "  ", "나".repeat(3001)))
			assertThat(subject(AdSubject.Mode.TOPIC, 0, 0, "주제", content).validate()).contains(TOPIC);
	}

	@Test
	void materialsKeepFactOrderAndOriginalIds() {
		var first = material("첫 제품");
		var second = material("둘째 제품");
		var logo = new AdPhoto(UUID.randomUUID(), null, null, AdPhoto.Kind.LOGO, "logo", "image/png", "logo.png");
		var raw = new AdMaterials(null, List.of(first, second), List.of(logo));
		var ctx = raw.assemble(new AdSubject(null, null, null,
				List.of(first.product().id(), second.product().id()), null));
		assertThat(ctx.facts()).extracting(AdFact::code).containsExactly("p1_fact_01", "p2_fact_01");
		assertThat(ctx.products()).containsExactly(first.product(), second.product());
		assertThat(ctx.assets()).containsExactly(first.assets().getFirst(), second.assets().getFirst(), logo);
		assertThat(ctx.product()).isNull();
		assertThat(ctx.facts().getFirst().id()).isEqualTo(first.facts().getFirst().id());
		assertThat(first.facts().getFirst().code()).isEqualTo("fact_01");
	}

	@Test
	void singleProductAndTopicAssemblyDiffer() {
		var product = material("제품");
		var raw = new AdMaterials(null, List.of(product), List.of());
		var ids = List.of(product.product().id());
		var single = raw.assemble(new AdSubject(null, null, null, ids, null));
		assertThat(single.product()).isEqualTo(product.product());
		assertThat(single.facts()).extracting(AdFact::code).containsExactly("fact_01");
		var topic = raw.assemble(new AdSubject(AdSubject.Mode.TOPIC, "주제", " 자료 ", ids, null));
		assertThat(topic.product()).isNull();
		assertThat(topic.facts()).extracting(AdFact::code).containsExactly("p1_fact_01", "topic_01");
		assertThat(topic.facts().getLast()).isEqualTo(new AdFact(null, "topic_01", " 자료 ", "사용자가 제공한 주제 자료 (게시 전 확인 필요)"));
		assertThat(new AdMaterials(null, List.of(), List.of()).assemble(
				new AdSubject(AdSubject.Mode.TOPIC, "주제", "자료", null, null)).facts()).hasSize(1);
	}

	@Test
	void editingKeepsEvidenceAndNormalizesTags() {
		var copy = Samples.productIntro();
		var edit = new CopyEdit(List.of(new CopyEdit.CardEdit(1, Map.of("title", " 새 제목 "))), " 캡션 ",
				Arrays.asList(null, "", "#", " 태 그 ", "#태그"), null).apply(copy);
		assertThat(edit.cards().getFirst().text("title")).isEqualTo("새 제목");
		assertThat(edit.cards().getFirst().slot("title").factIds()).isEqualTo(copy.cards().getFirst().slot("title").factIds());
		assertThat(edit.cards().get(1)).isEqualTo(copy.cards().get(1));
		assertThat(edit.caption()).isEqualTo("캡션");
		assertThat(edit.hashtags()).containsExactly("#태그");
		var old = copy.withHashtags(List.of("#1", "#2", "#3", "#4", "#5", "#6"));
		assertThat(new CopyEdit(null, null, null, null).apply(old).hashtags()).containsExactly("#1", "#2", "#3", "#4", "#5");
		assertThat(new CopyEdit(null, null, old.hashtags(), null).apply(old).hashtags()).hasSize(6);
	}

	@Test
	void editErrorsKeepOriginalMessages() {
		var copy = Samples.productIntro();
		for (int index : List.of(0, copy.cards().size() + 1))
			assertThatThrownBy(() -> new CopyEdit(List.of(new CopyEdit.CardEdit(index, null)), null, null, null).apply(copy))
					.isInstanceOf(IllegalArgumentException.class).hasMessage("없는 카드: " + index);
		assertThatThrownBy(() -> new CopyEdit(List.of(new CopyEdit.CardEdit(1, Map.of("missing", "값"))), null, null, null).apply(copy))
				.hasMessage("1번 카드에 'missing' 칸이 없습니다");
		assertThatThrownBy(() -> new CopyEdit(null, null, null, -1).apply(copy)).hasMessage("없는 표지 다른 안: -1");
	}

	@Test
	void coverChoiceMovesFactsAndKeepsOldOption() {
		var original = Samples.productIntro();
		var option = new CoverOption("QUESTION", "다른 제목", "다른 부제", List.of("fact_02"));
		var copy = original.withCoverOptions(List.of(option));
		var edited = new CopyEdit(List.of(new CopyEdit.CardEdit(1, Map.of("title", "고친 제목"))), null, null, 0).apply(copy);
		assertThat(edited.cards().getFirst().slot("title").factIds()).containsExactly("fact_02");
		assertThat(edited.cards().getFirst().slot("subtitle").factIds()).containsExactly("fact_02");
		assertThat(edited.coverOptions().getFirst().title()).isEqualTo(original.cards().getFirst().text("title"));
		assertThat(copy.coverOptions()).containsExactly(option);
	}

	private static AdSubject subject(AdSubject.Mode mode, int products, int photos, String topic, String content) {
		return new AdSubject(mode, topic, content, ids(products), ids(photos));
	}

	private static List<UUID> ids(int count) {
		return IntStream.range(0, count).mapToObj(i -> UUID.randomUUID()).toList();
	}

	private static AdMaterials.ProductMaterials material(String name) {
		return new AdMaterials.ProductMaterials(new AdProduct(UUID.randomUUID(), UUID.randomUUID(), name, null, null),
				List.of(new AdFact(UUID.randomUUID(), "fact_01", "내용", "근거")),
				List.of(new AdPhoto(UUID.randomUUID(), null, null, AdPhoto.Kind.PRODUCT, name, "image/png", name)));
	}
	@org.junit.jupiter.api.Test
	void numericPriceIsFormattedWithoutChangingStoredValue() {
		for (String raw : new String[] { "22000", "22,000", " 22 000 " }) {
			var product = app.briefly.support.Samples.product().withPrice(raw);
			assertThat(product.displayPrice()).isEqualTo("22,000원");
			assertThat(product.price()).isEqualTo(raw);
		}
		for (String raw : new String[] { "22,000원", "2만원대", null, "", " " })
			assertThat(app.briefly.support.Samples.product().withPrice(raw).displayPrice()).isEqualTo(raw);
	}

}
