package app.adcheck.ad.domain;

import java.util.List;
import java.util.Set;

import app.adcheck.ad.domain.context.AdPhoto;
import app.adcheck.ad.domain.look.CreativeChoice;

/** 카피 결과 (규격 2). 엔진(A)이 만들고 렌더러(B)가 받는다. */
public record CopyResult(TemplateType template, List<CardCopy> cards, String caption, List<String> hashtags,
		List<CoverOption> coverOptions, AdSubject subject) {

	public CopyResult(TemplateType template, List<CardCopy> cards, String caption, List<String> hashtags, List<CoverOption> coverOptions) {
		this(template, cards, caption, hashtags, coverOptions, null);
	}

	public CopyResult {
		cards = cards == null ? List.of() : List.copyOf(cards);
		hashtags = hashtags == null ? List.of() : List.copyOf(hashtags);
		coverOptions = coverOptions == null ? List.of() : List.copyOf(coverOptions);
	}

	public CopyResult(TemplateType template, List<CardCopy> cards, String caption, List<String> hashtags) {
		this(template, cards, caption, hashtags, List.of());
	}

	/** 카드 목록만 바꾼 사본. */
	public CopyResult withCards(List<CardCopy> value) {
		return new CopyResult(template, value, caption, hashtags, coverOptions, subject);
	}

	/** 캡션만 바꾼 사본. */
	public CopyResult withCaption(String value) {
		return new CopyResult(template, cards, value, hashtags, coverOptions, subject);
	}

	/** 해시태그만 바꾼 사본. */
	public CopyResult withHashtags(List<String> value) {
		return new CopyResult(template, cards, caption, value, coverOptions, subject);
	}

	/** 표지 다른 안만 바꾼 사본. */
	public CopyResult withCoverOptions(List<CoverOption> value) {
		return new CopyResult(template, cards, caption, hashtags, value, subject);
	}

	/** 이 카피의 카드 규격 (카드 수에 맞춘 틀) */
	public List<CardSpec> specs() {
		if (template.usesRoleSlots()) return cards.stream().map(MixedFlow::spec).toList();
		return subject == null ? template.cards(cards.size()) : subject.specs(template, cards.size());
	}

	/** 저장 모양을 바꾸지 않고 브리프의 방향으로 규격을 복원한다. */
	public List<CardSpec> specs(CreativeChoice choice) {
		return CardFlow.apply(specs(), choice, subject);
	}

	/** 표지를 맨 앞 사진으로 정하는 구성인지: 표지에 사진이 들어가고, 여러 제품을 나눠 싣는 광고가 아닐 때. AI 지시문도 이것을 본다 */
	public boolean fixesCover(CreativeChoice choice) {
		if (subject != null && subject.grouped() || cards.isEmpty()) return false;
		List<CardSpec> specs = specs(choice);
		return !specs.isEmpty() && !specs.getFirst().textOnly();
	}

	/** 제품 카드에는 그 제품의 사진만 들어간다. 표지와 끝 카드는 공통이다. */
	public boolean matchesSubject(int card, AdPhoto asset) {
		if (subject == null) return true;
		int owner = subject.productIndex(card, cards.size());
		return owner < 0 || subject.productIds().get(owner).equals(asset.productId());
	}

	/** 카드 배경으로 쓸 사진의 카드 번호. 제품 카드 배경은 같은 제품의 카드 사진만 쓴다. 공통 카드와 한 제품 광고는 기존 대표 사진을 쓴다. */
	public Integer backdropCard(int card, Set<Integer> photoCards) {
		int owner = subject == null || !subject.grouped() ? -1 : subject.productIndex(card, cards.size());
		// Integer.valueOf: 그냥 1이면 삼항식이 int가 되어 사진이 없을 때 null을 풀다가 멈춘다
		if (owner < 0) return photoCards.contains(1) ? Integer.valueOf(1) : photoCards.stream().findFirst().orElse(null);
		if (photoCards.contains(card)) return card;
		return photoCards.stream().filter(c -> subject.productIndex(c, cards.size()) == owner)
				.sorted().findFirst().orElse(null);
	}

	/** 카드 글을 쓰지 않는 구성은 캡션·해시태그만 검수한다. */
	public CopyResult reviewCopy() {
		return template == null || template.writesCardCopy() ? this : withCards(List.of()).withCoverOptions(List.of());
	}

	public record KnowledgeLine(int cardIndex, String slot, String text) {}

	public List<KnowledgeLine> knowledge() {
		return cards.stream().flatMap(c -> c.slots().stream().filter(SlotCopy::generalKnowledge)
				.map(s -> new KnowledgeLine(c.index(), s.name(), s.text()))).toList();
	}

	public boolean hasGeneralKnowledge() {
		return cards.stream().flatMap(c -> c.slots().stream()).anyMatch(SlotCopy::generalKnowledge);
	}
}
