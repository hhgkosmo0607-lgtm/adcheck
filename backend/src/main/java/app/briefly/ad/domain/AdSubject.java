package app.briefly.ad.domain;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** 제작 대상. 제품 순서와 주제 자료는 브리프에 저장해 다시 만들 때도 유지한다. */
public record AdSubject(Mode mode, String topic, String content, List<UUID> productIds, List<UUID> photoIds) {
	public enum Mode { PRODUCTS, TOPIC }

	public AdSubject {
		mode = mode == null ? Mode.PRODUCTS : mode;
		productIds = productIds == null ? List.of() : List.copyOf(productIds);
		photoIds = photoIds == null ? List.of() : List.copyOf(photoIds);
	}

	/** 처음 발견한 입력 오류. HTTP 오류로 바꾸는 일은 유스케이스가 맡는다. */
	public Optional<String> validate() {
		if (productIds.size() > 8 || new HashSet<>(productIds).size() != productIds.size())
			return Optional.of("제품은 중복 없이 최대 8개까지 골라주세요");
		// 표지·지식·정리 카드와 함께 최대 10장 안에 들어야 한다.
		if (mode == Mode.TOPIC && productIds.size() > 7)
			return Optional.of("주제 정보글에 연결할 관련 제품은 7개까지 골라주세요");
		if (photoIds.size() > 15) return Optional.of("주제 사진은 최대 15장까지 올려주세요");
		if (mode == Mode.PRODUCTS && productIds.isEmpty()) return Optional.of("제품을 하나 이상 골라주세요");
		if (mode == Mode.TOPIC && (topic == null || topic.isBlank() || topic.length() > 200 ||
				content == null || content.isBlank() || content.length() > 3000))
			return Optional.of("주제(200자 이내)와 꼭 넣을 내용·자료(3000자 이내)를 적어주세요");
		return Optional.empty();
	}

	public boolean singleProduct() {
		return mode == Mode.PRODUCTS && productIds.size() == 1;
	}

	public boolean grouped() {
		return productIds.size() > 1;
	}

	/** 가운데 제품 카드에 소개 순서대로 배정한다. 표지·마지막은 공통이다. */
	public int productIndex(int index, int count) {
		if (productIds.isEmpty() || index <= 1 || index >= count) return -1;
		if (mode == Mode.TOPIC) return index < count - productIds.size() ? -1 : index - (count - productIds.size());
		return Math.min(productIds.size() - 1, (index - 2) * productIds.size() / (count - 2));
	}

	public String prefix(int productIndex) {
		return "p" + (productIndex + 1) + "_";
	}

	public List<CardSpec> specs(TemplateType template, int count) {
		if (!grouped() && mode != Mode.TOPIC) return template.cards(count);
		var cards = new ArrayList<CardSpec>();
		cards.add(CardSpec.of(CardRole.COVER, PhotoKind.PRODUCT, SlotSpec.title(20), SlotSpec.subtitle(30)));
		for (int i = 2; i < count; i++) {
			cards.add(mode == Mode.TOPIC && productIndex(i, count) < 0
					? CardSpec.knowledge(CardRole.KNOWLEDGE, SlotSpec.title(20), SlotSpec.claimBody(90))
					: CardSpec.of(CardRole.BENEFIT, PhotoKind.PRODUCT, SlotSpec.title(20), SlotSpec.claimBody(70)));
		}
		cards.add(CardSpec.of(CardRole.CTA, null, SlotSpec.title(18), SlotSpec.body(50)));
		return List.copyOf(cards);
	}
}
