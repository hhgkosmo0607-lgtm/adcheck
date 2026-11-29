package app.adcheck.ad.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

import static app.adcheck.ad.domain.CardRole.*;
import static app.adcheck.ad.domain.SlotSpec.*;

/**
 * 카드 틀. 장르별 구성과 직접 고르는 사진 구성을 정의한다.
 * 칸별 최대 글자 수는 여기 한 곳에만 있고, 엔진과 렌더러가 같이 쓴다.
 * 인스타 캐러셀 최대 10장 안으로 맞춘다.
 */
public enum TemplateType {

	MIXED("혼합형", "표지 → 특징(소개) → 사진 → 특징(정보) → 생활 장면 → 특징(룩북) → 상세 정보 → 후기·혜택(넣은 것만) → 구매", List.of(Goal.PURCHASE, Goal.AWARENESS, Goal.INTEREST), List.of(
			CardSpec.of(COVER, PhotoKind.PRODUCT, title(18), subtitle(28)),
			CardSpec.of(BENEFIT, PhotoKind.DETAIL, title(18), claimBody(70)),
			CardSpec.of(CTA, PhotoKind.PRODUCT, title(18), body(50)))),

	PHOTO_ONLY("사진형", "표지에 브랜드·제품명, 나머지는 사진만", List.of(), List.of(
			CardSpec.of(COVER, PhotoKind.PRODUCT, title(30), subtitle(20)),
			CardSpec.of(PHOTO, PhotoKind.PRODUCT))),

	PRODUCT_INTRO("제품 소개형", "신제품, 첫 게시", List.of(Goal.PURCHASE, Goal.AWARENESS, Goal.INTEREST), List.of(
			CardSpec.of(COVER, PhotoKind.PRODUCT, title(18), subtitle(28)),
			CardSpec.of(PROBLEM, null, title(20), body(60)),
			CardSpec.of(PRODUCT, PhotoKind.PRODUCT, title(20), body(60)),
			CardSpec.of(BENEFIT, PhotoKind.DETAIL, title(18), claimBody(70)),
			CardSpec.of(BENEFIT, PhotoKind.SCENE, title(18), claimBody(70)),
			CardSpec.of(BENEFIT, PhotoKind.DETAIL, title(18), claimBody(70)),
			CardSpec.of(HOW_TO, PhotoKind.SCENE, title(18), body(80)),
			CardSpec.of(CTA, null, title(18), body(50)))),

	/**
	 * 의류·패션 룩북형 (6장). 사진이 주인공이라 글은 짧게: 표지(훅) → 룩·핏 → 소재 → 디테일 → 사이즈·컬러 → 구매.
	 * 사진은 표지·룩·소재·디테일에 한 장씩, 모자라면 같은 사진을 다시 쓴다
	 */
	FASHION_LOOK("룩북형", "의류·패션: 사진 위주, 글은 한 줄", List.of(Goal.AWARENESS, Goal.PURCHASE, Goal.INTEREST), List.of(
			CardSpec.of(COVER, PhotoKind.PRODUCT, title(14), subtitle(24)),
			CardSpec.of(PRODUCT, PhotoKind.SCENE, title(16), body(40)),
			CardSpec.of(BENEFIT, PhotoKind.DETAIL, title(14), claimBody(46)),
			CardSpec.of(BENEFIT, PhotoKind.DETAIL, title(14), claimBody(46)),
			CardSpec.of(BENEFIT, PhotoKind.DETAIL, title(14), claimBody(56)),
			CardSpec.of(CTA, null, title(16), body(40)))),

	/**
	 * 프로그램·앱·서비스 소개형 (7장): 표지(구체적 고통·결과) → 문제 → 해결 화면 → 기능 3가지(화면 캡처) → 체험·다운로드.
	 * 사진 칸에는 앱 화면 캡처를 쓴다.
	 */
	APP_SHOWCASE("서비스 소개형", "프로그램·앱: 문제를 보여주고 화면으로 해결", List.of(Goal.AWARENESS, Goal.INTEREST, Goal.PURCHASE), List.of(
			CardSpec.of(COVER, PhotoKind.PRODUCT, title(16), subtitle(26)),
			CardSpec.of(PROBLEM, null, title(18), body(46)),
			CardSpec.of(PRODUCT, PhotoKind.PRODUCT, title(16), body(46)),
			CardSpec.of(BENEFIT, PhotoKind.DETAIL, title(14), claimBody(50)),
			CardSpec.of(BENEFIT, PhotoKind.DETAIL, title(14), claimBody(50)),
			CardSpec.of(BENEFIT, PhotoKind.SCENE, title(14), claimBody(50)),
			CardSpec.of(CTA, null, title(16), body(40)))),

	INFO("정보형", "신뢰 쌓기, 광고 거부감 줄이기", List.of(Goal.INTEREST, Goal.AWARENESS), List.of(
			// 정보형은 광고 느낌을 줄이려고 사진을 적게 쓴다: 표지와 제품 연결 카드만
			CardSpec.of(COVER, PhotoKind.PRODUCT, title(20), subtitle(30)),
			CardSpec.knowledge(KNOWLEDGE, title(20), claimBody(90)),
			CardSpec.knowledge(KNOWLEDGE, title(20), claimBody(90)),
			CardSpec.knowledge(KNOWLEDGE, title(20), claimBody(90)),
			CardSpec.knowledge(KNOWLEDGE, title(20), claimBody(90)),
			CardSpec.of(BRIDGE, PhotoKind.PRODUCT, title(20), claimBody(70)),
			CardSpec.of(CTA, null, title(18), body(50))));

	public static final int CAPTION_MAX = 2200;
	// 인스타 규칙: 2025-12-18부터 게시물당 해시태그는 최대 5개.
	public static final int HASHTAG_MAX = 5;

	private final String label;
	private final String whenToUse;
	private final List<Goal> goals;
	private final List<CardSpec> cards;

	TemplateType(String label, String whenToUse, List<Goal> goals, List<CardSpec> cards) {
		this.label = label;
		this.whenToUse = whenToUse;
		this.goals = goals;
		this.cards = cards;
	}

	/** 직접 고른 사진 구성의 제작 정책. 종류별 차이는 이곳에서만 정한다. */
	public boolean writesCardCopy() { return this != PHOTO_ONLY; }
	public boolean autoSelectable() { return !goals.isEmpty(); }
	public boolean plansCards() { return writesCardCopy(); }
	public boolean aiDesign() { return writesCardCopy() && !mixed(); }
	public boolean mixed() { return this == MIXED; }
	/** 자료에 따라 역할·장수를 정하며 예시의 카드 흐름으로 바꾸지 않는다. */
	public boolean fixedCardFlow() { return this == MIXED; }
	/** 특징 카드마다 코드가 서로 다른 근거를 배정한다. */
	public boolean assignsFeatureFacts() { return this == MIXED; }
	/** 후기·혜택 추가 자료를 독립 카드에 싣는다. */
	public boolean supportsExtras() { return this == MIXED; }
	/** 카드 역할마다 정해진 글·사진 칸을 쓴다. */
	public boolean usesRoleSlots() { return this == MIXED; }
	/** 사진 중복을 막고 생활 장면 카드에는 장면 사진만 쓴다. */
	public boolean requiresRolePhotos() { return this == MIXED; }
	/** 글이 넘치면 사진을 빼고 글 칸을 늘릴 수 있다. */
	public boolean canRemovePhotoForText() { return writesCardCopy() && !usesRoleSlots(); }
	/** 혜택 카드에 반드시 담을 판매 조건의 수. */
	public int requiredOfferTexts() { return supportsExtras() ? 4 : 3; }
	/** 앱 화면 캡처를 제품 사진으로 취급한다. */
	public boolean screenPhotos() { return this == APP_SHOWCASE; }

	public boolean automaticCount() { return cardsForPhotos() || mixed(); }
	/** 글을 쓰는 틀은 모두 AI가 카드 글에 맞는 사진을 고른다 (혼합형 포함, 10/21). 사진만 구성은 순서 그대로 */
	public boolean aiPicksPhotos() { return writesCardCopy(); }
	public boolean cardsForPhotos() { return !writesCardCopy(); }
	public boolean minimalPhotos() { return !writesCardCopy(); }
	/** 사진 카드 글이 짧아(사진이 주인공) 사진을 꽉 채우고 짧은 설명을 띠 위에 쓰는 틀 */
	/** 사진이 주인공인 틀은 내용 장수도 쓸 수 있는 사진 수 안으로 맞춘다. */
	public int contentCapacity(int facts, int photos) {
		return this == INFO ? MAX_CARDS : captionsPhotos() ? Math.min(facts, photos) : facts;
	}

	/** 룩북은 사진 종류가 모자라면 다른 사진·같은 사진으로 빈 내용 카드를 채운다. */
	public boolean fillsContentPhotos() { return this == FASHION_LOOK; }

	public boolean captionsPhotos() { return this == FASHION_LOOK; }

	public String label() {
		return label;
	}

	public String whenToUse() {
		return whenToUse;
	}

	/** 틀이 본래 가진 카드 (장수를 따로 정하지 않았을 때) */
	public List<CardSpec> cards() {
		return cards;
	}

	/** 인스타 캐러셀 최대 장수 */
	public static final int MAX_CARDS = 10;
	/** 광고 제작의 기본 장수 */
	public static final int DEFAULT_CARDS = 8;

	/**
	 * 이 틀로 만들 수 있는 가장 적은 장수. 사진 구성은 표지·사진 두 장부터, 나머지는 내용 카드가 하나는 있어야 한다
	 * (정보형은 지식 카드와 제품 연결이 함께 있어야 뜻이 있어 4장부터)
	 */
	public int minCards() {
		return !writesCardCopy() ? 2 : this == INFO ? 4 : 3;
	}

	/** 줄일 때 가운데 카드를 남기는 순서 (cards()의 위치, 앞이 더 중요). 핵심 장점 카드가 가장 먼저 남는다. */
	private int[] keepOrder() {
		return switch (this) {
			case PRODUCT_INTRO -> new int[] { 3, 2, 1, 4, 5, 6 };
			case FASHION_LOOK -> new int[] { 2, 1, 3, 4 };
			case APP_SHOWCASE -> new int[] { 3, 1, 2, 4, 5 };
			case MIXED -> new int[] { 1 };
			case PHOTO_ONLY -> new int[] {};
			case INFO -> new int[] { 5, 1, 2, 3, 4 };
		};
	}

	/** 늘릴 때 구매 안내 앞에 더하는 카드 */
	private CardSpec extraCard() {
		return switch (this) {
			case PRODUCT_INTRO -> CardSpec.of(BENEFIT, PhotoKind.DETAIL, title(18), claimBody(70));
			case FASHION_LOOK -> CardSpec.of(BENEFIT, PhotoKind.DETAIL, title(14), claimBody(46));
			case APP_SHOWCASE -> CardSpec.of(BENEFIT, PhotoKind.DETAIL, title(14), claimBody(50));
			case MIXED -> MixedFlow.spec(BENEFIT);
			case PHOTO_ONLY -> CardSpec.of(PHOTO, PhotoKind.PRODUCT);
			case INFO -> CardSpec.knowledge(KNOWLEDGE, title(20), claimBody(90));
		};
	}

	/**
	 * 원하는 장수의 카드 목록. 표지(첫 장)와 구매 안내(마지막 장)는 항상 두고,
	 * 줄이면 중요도가 낮은 가운데 카드부터 빼고, 늘리면 구매 안내 앞에 같은 종류의 카드를 더한다.
	 *
	 * @throws IllegalArgumentException 이 틀의 최소·최대(10장) 밖일 때
	 */
	public List<CardSpec> cards(int count) {
		if (count < minCards() || count > MAX_CARDS) {
			throw new IllegalArgumentException(label + "은(는) " + minCards() + "~" + MAX_CARDS + "장으로 만들 수 있어요");
		}
		int natural = cards.size();
		if (count == natural) return cards;
		var out = new ArrayList<CardSpec>();
		if (count < natural) {
			var keep = new TreeSet<Integer>();
			int[] order = keepOrder();
			for (int i = 0; i < count - 2; i++) keep.add(order[i]);
			out.add(cards.getFirst());
			keep.forEach(i -> out.add(cards.get(i)));
		} else {
			out.addAll(cards.subList(0, natural - 1));
			for (int i = natural; i < count; i++) out.add(extraCard());
		}
		out.add(cards.getLast());
		return List.copyOf(out);
	}

	/** 목적에 맞는 틀 추천. 앞쪽이 더 잘 맞는 틀이다. */
	public static List<TemplateType> recommendFor(Goal goal) {
		var fit = new ArrayList<TemplateType>();
		for (TemplateType t : values()) {
			if (t.autoSelectable() && t.goals.getFirst() == goal) fit.add(t);
		}
		for (TemplateType t : values()) {
			if (!fit.contains(t) && t.goals.contains(goal)) fit.add(t);
		}
		for (TemplateType t : values()) {
			if (t.autoSelectable() && !fit.contains(t)) fit.add(t);
		}
		return fit.subList(0, Math.min(2, fit.size()));
	}
}
