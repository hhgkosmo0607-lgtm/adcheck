package app.adcheck.ad.domain.check;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.regex.Pattern;

import app.adcheck.ad.domain.Brief;
import app.adcheck.ad.domain.CardCopy;
import app.adcheck.ad.domain.CardRole;
import app.adcheck.ad.domain.CopyNotice;
import app.adcheck.ad.domain.CopyResult;
import app.adcheck.ad.domain.SlotCopy;
import app.adcheck.ad.domain.context.AdContext;

/** 제작 때만 보는 반복·구매 행동·사진 묘사·말투 품질. 직접 편집의 저장을 막지 않는다. */
public final class CopyQuality {
	private CopyQuality() {}

	// 반복 판단에서 빼는 말과 제작 품질을 검사하는 표현.
	private static final String TITLE_WORD_SEPARATOR = "[^가-힣A-Za-z0-9®]+";
	private static final String TITLE_GENERIC_WORDS = "제품|디자인|구성|제작|형태|모습|스타일|사용";
	private static final String NON_CONTENT_CHARACTERS = "[^가-힣A-Za-z0-9]";
	private static final String MANUFACTURED_DESCRIPTION = "제작된\\s+[^.!?]*입니다[.!?]*$";
	private static final String REPETITION_ENDINGS = "사용하여|사용한|제작되었습니다|제작된|이에요|예요|구성된|배치된|갖춘|전체적인|입니다|습니다|합니다|됩니다|있습니다";
	private static final String BODY_GENERIC_WORDS = "제품|디자인|구성|제작|형태|모습|스타일|사용|조합";
	private static final String BODY_WORD_SEPARATOR = "[^가-힣A-Za-z0-9]+";
	private static final String PARTICLES = "(?:으로|에서|으로서|에는|의|을|를|이|가|은|는|에|와|과|로)$";
	private static final String NON_DIGITS = "[^0-9]";
	private static final String WHITESPACE = "\\s";
	private static final String PURCHASE_LABEL = "(?:구매|프로필링크|제품|상품|링크)(?:안내|정보)";
	private static final String PURCHASE_SENTENCE = "(?s)(?=.*(?:보세요|봐요|확인|구매|골라|고르|둘러|선택|주문|담아|만나|살펴|찾아|받아|시작|다운로드|설치|체험|신청|예약|방문|문의|저장|공유)).*(?:세요|봐요|보아요|해요|하셔요|십시오|합시다|하자|해|봐)[.!?…\\s]*$";
	private static final String SENTENCE_END = "[.!?…\\s]+$";
	private static final String PHOTO_DESCRIPTION = "(?s).*(?:모습(?:입니다)?|형태(?:입니다)?|확인하실 수 있습니다|보여줍니다|보여드립니다|사진을 담았습니다)$";
	private static final String BENEFIT_EXPRESSION = "(?s).*(?:편하|편하게|원하는|도와|하기 좋|하기 좋은|걸치기 좋|들기 좋|할 수).*$";
	/** 격식체 끝맺음: ~니다, ~십시오/~시오 (같은 격식체로 본다) */
	private static final List<String> FORMAL_ENDINGS = List.of("니다", "시오");
	private static final List<String> CASUAL_ENDINGS = List.of("요", "죠");

	private static final Pattern FACT_MEASURE = Pattern.compile("\\d[\\d.,]*\\s*(?:%|cm|mm|ml|kg|g|L|인치|㎝|㎜|㎖|ℓ)(?![A-Za-z])", Pattern.CASE_INSENSITIVE);
	private static final String NON_NOUN_ENDINGS = ".*(?:요|죠|다|까|한|하는|되는|있는|없는|좋은|적인|쓸)$";
	private static final int MIN_PHRASE_WORDS = 2;
	private static final List<String> PURCHASE_BUTTON_TITLES = List.of("지금확인하기", "자세히보기", "구매하기", "확인하기", "지금구매하기");
	private static final Pattern MANUAL_STYLE = Pattern.compile("[을를]\\s*사용하여|(?:으로|로)\\s*완성한|설계로|[을를]\\s*유지합니다|부담\\s*없이|기본으로\\s*사용하기\\s*좋|제공합니다|선사합니다|돋보이게\\s*합니다");
	private static final Pattern ACCESSORY = Pattern.compile("백팩|가방|데이팩|소품|지갑|파우치|키링");
	private static final String WEARING = "착용합니다";
	private static final String PHRASE_WORD = "[가-힣A-Za-z0-9%]+";
	private static final String PHRASE_SEPARATOR = "\\s+";
	private static final String CAN_DO = "할 수 있습니다";
	private static final int REPEATED_CAN_DO = 2;

	/** 숫자·단위와 이어진 명사구는 빈말을 덧붙여도 반복이다. */
	private static boolean repeatsFactPhrase(String title, String body) {
		if (title == null || body == null) return false;
		if (FACT_MEASURE.matcher(title).results().anyMatch(m -> body.contains(m.group()))) return true;
		var words = title.split(PHRASE_SEPARATOR);
		for (int i = 0; i <= words.length - MIN_PHRASE_WORDS; i++) {
			String first = words[i], second = words[i + 1];
			if (nounPhrase(first, second) && body.contains(first + " " + second)) return true;
		}
		return false;
	}

	/** 제목과 캡션에서 같은 기준으로 이어진 명사 두 낱말을 고른다. */
	static boolean nounPhrase(String first, String second) {
		return nounPhrase(first, second, 2);
	}

	static boolean nounPhrase(String first, String second, int minimumWordLength) {
		return first.length() >= minimumWordLength && second.length() >= minimumWordLength
				&& first.matches(PHRASE_WORD) && second.matches(PHRASE_WORD)
				&& !first.matches(NON_NOUN_ENDINGS) && !second.matches(NON_NOUN_ENDINGS);
	}

	/** 조사·빈말을 빼고도 제목의 뜻만 남는 본문을 찾는다. */
	public static boolean repeats(String title, String body) {
		if (title == null || body == null) return false;
		if (repeatsFactPhrase(title, body)) return true;
		var words = Arrays.stream(title.split(TITLE_WORD_SEPARATOR))
				.map(CopyQuality::stem).filter(w -> w.length() >= 2 && !w.matches(TITLE_GENERIC_WORDS)).distinct()
				.sorted(Comparator.comparingInt(String::length).reversed()).toList();
		if (words.isEmpty() || title.replaceAll(NON_CONTENT_CHARACTERS, "").length() < 3) return false;
		String rest = body.replaceAll(MANUFACTURED_DESCRIPTION, "제작된");
		int matched = 0;
		for (String word : words) {
			if (rest.contains(word)) { matched++; rest = rest.replace(word, " "); }
		}
		if (matched < Math.max(1, (int) Math.ceil(words.size() * 0.7))) return false;
		rest = rest.replaceAll(REPETITION_ENDINGS, " ");
		rest = rest.replaceAll(BODY_GENERIC_WORDS, " ");
		String added = Arrays.stream(rest.split(BODY_WORD_SEPARATOR))
				.map(CopyQuality::stem).filter(w -> w.length() >= 2).collect(Collectors.joining());
		return added.length() <= 3;
	}

	private static String stem(String word) {
		return word.replaceFirst(PARTICLES, "");
	}

	/** 제작 때만 부분 수정한다. 직접 편집의 저장 조건에는 넣지 않는다. */
	public static List<Problem> repetitions(CopyResult copy, String price) {
		var out = new ArrayList<Problem>();
		String priceDigits = price == null ? "" : price.replaceAll(NON_DIGITS, "");
		String cover = copy.cards().isEmpty() ? null : copy.cards().getFirst().text("title");
		var earlierBodies = new ArrayList<String>();
		for (CardCopy card : copy.cards()) {
			String title = card.text("title"), body = card.text("body");
			if (card.role() == CardRole.CTA) {
				if (priceDigits.length() >= 3) for (SlotCopy slot : card.slots()) {
					if (slot.text() != null && slot.text().replaceAll(NON_DIGITS, "").contains(priceDigits))
						out.add(Problem.format(card.index(), slot.name(), CopyRule.PRICE_REPEAT, "가격은 상자에 자동으로 들어갑니다. 문장에는 행동을 이끄는 말만 쓰세요"));
				}
				if (title != null && (title.replaceAll(WHITESPACE, "").matches(PURCHASE_LABEL)
						|| PURCHASE_BUTTON_TITLES.contains(title.replaceAll(WHITESPACE, ""))))
					out.add(Problem.format(card.index(), "title", CopyRule.PURCHASE_TITLE, "역할 이름이나 안내문 대신 행동을 이끄는 제목을 쓰세요"));
				if (body != null && !body.matches(PURCHASE_SENTENCE))
					out.add(Problem.format(card.index(), "body", CopyRule.PURCHASE_ACTION, "사러 가거나 확인하도록 권하는 문장으로 끝내세요. 링크 낱말은 필수가 아닙니다"));
				if (earlierBodies.stream().anyMatch(old -> repeats(old, body))) repeat(out, card, "body", CopyRule.PREVIOUS_REPEAT);
			} else if (card.role() == CardRole.COVER) {
				if (repeats(title, card.text("subtitle"))) repeat(out, card, "subtitle", CopyRule.TITLE_REPEAT);
				if (copy.cards().stream().filter(c -> c.role() == CardRole.BENEFIT)
						.anyMatch(c -> repeatsFactPhrase(c.text("title"), card.text("subtitle"))))
					repeat(out, card, "subtitle", CopyRule.COVER_REPEAT);
			} else {
				if (repeats(title, body)) repeat(out, card, "body", CopyRule.TITLE_REPEAT);
				if (card.role() == CardRole.BENEFIT) {
					if (repeats(cover, title)) repeat(out, card, "title", CopyRule.COVER_REPEAT);
					if (repeats(cover, body)) repeat(out, card, "body", CopyRule.COVER_REPEAT);
				}
			}
			if (body != null && !body.isBlank()) earlierBodies.add(body);
		}
		return out;
	}

	private static void repeat(List<Problem> out, CardCopy card, String slot, CopyRule rule) {
		out.add(Problem.format(card.index(), slot, rule,
				"같은 말을 되풀이합니다. 본문은 그 사실이 쓰는 사람에게 왜 좋은지 한 문장으로 쓰세요. 제목 낱말을 되풀이하지 말고 사실에 없는 효과는 쓰지 마세요"));
	}

	/** 제작 품질은 저장을 막는 규칙과 나눠서 검사한다. */
	public static List<Problem> quality(CopyResult copy, Brief brief, AdContext ctx) {
		if (!brief.template().writesCardCopy()) return CaptionQuality.check(copy.caption(), brief);
		var out = new ArrayList<>(repetitions(copy, ctx.product() == null ? null : ctx.product().price()));
		out.addAll(bodyStyle(copy, brief));
		out.addAll(manualStyle(copy, ctx));
		out.addAll(CaptionQuality.check(copy.caption(), brief));
		for (var card : copy.cards()) {
			if (!card.role().carriesProduct() || card.text("body") == null) continue;
			String body = card.text("body").replaceAll(WHITESPACE, "");
			boolean brandRepeated = ctx.brand() != null && containsName(body, ctx.brand().name());
			boolean productRepeated = ctx.product() != null && containsName(body, ctx.product().name());
			if (brandRepeated || productRepeated) out.add(Problem.format(card.index(), "body", CopyRule.NAME_REPEAT,
					"브랜드와 제품명은 틀에 자동으로 붙습니다. 본문에서는 이름을 빼고 행동을 권하세요"));
		}
		return out;
	}

	private static boolean containsName(String body, String name) {
		return name != null && !name.isBlank() && body.contains(name.replaceAll(WHITESPACE, ""));
	}

	/** 후기·판매 조건 원문은 보존하고 걸린 카드 칸만 고친다. */
	private static List<Problem> manualStyle(CopyResult copy, AdContext ctx) {
		var out = new ArrayList<Problem>();
		boolean accessory = ctx.product() != null && ctx.product().name() != null
				&& ACCESSORY.matcher(ctx.product().name()).find();
		long canDoCount = copy.cards().stream().filter(c -> c.role().checksBodyStyle())
				.flatMap(c -> c.slots().stream()).filter(s -> s.text() != null)
				.mapToLong(s -> s.text().split(CAN_DO, -1).length - 1).sum();
		for (var card : copy.cards()) {
			if (!card.role().checksBodyStyle()) continue;
			for (var slot : card.slots()) {
				String text = slot.text();
				if (text != null && (MANUAL_STYLE.matcher(text).find()
						|| accessory && text.contains(WEARING)
						|| canDoCount >= REPEATED_CAN_DO && text.contains(CAN_DO)))
					out.add(Problem.format(card.index(), slot.name(), CopyRule.AI_STYLE,
							"번역투·설명서 말투 대신 친구에게 말하듯 짧게 쓰세요. 사실에 없는 기능은 더하지 마세요"));
			}
		}
		return out;
	}

	public static List<CopyNotice> qualityNotices(CopyResult copy, Brief brief, AdContext ctx) {
		return quality(copy, brief, ctx).stream().map(p -> new CopyNotice(CopyNotice.Kind.STYLE,
				p.card(), p.slot(), p.card() == 0 ? copy.caption() : copy.cards().get(p.card() - 1).text(p.slot()),
				"문구를 확인해 주세요: " + p.reason())).toList();
	}

	/** 본문만 사진 묘사·광고 안 말투를 검사한다. 제목과 표지 부제는 제외한다. */
	public static List<Problem> bodyStyle(CopyResult copy, Brief brief) {
		var out = new ArrayList<Problem>();
		var bodies = copy.cards().stream().filter(c -> c.role().checksBodyStyle() && c.text("body") != null && !c.text("body").isBlank()).toList();
		var counts = new LinkedHashMap<String, Integer>();
		bodies.forEach(c -> counts.merge(register(c.text("body")), 1, Integer::sum));
		String preferred = counts.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse("");
		preferred = brief.preferredRegister(preferred);
		for (var card : bodies) {
			String text = card.text("body");
			if (describesPhoto(text))
				out.add(Problem.format(card.index(), "body", CopyRule.PHOTO_DESCRIPTION, "사진을 묘사하지 말고 쓰는 사람에게 좋은 점을 쓰세요. 사실에 없는 효과는 쓰지 마세요"));
			if (!register(text).equals(preferred)) out.add(Problem.format(card.index(), "body", CopyRule.MIXED_REGISTER, "본문 끝맺음을 " + preferred + "로 맞추세요. 제목은 명사로 끝나도 됩니다"));
		}
		return out;
	}

	private static boolean describesPhoto(String text) {
		String clean = text.replaceAll(SENTENCE_END, "");
		return clean.matches(PHOTO_DESCRIPTION)
				&& !clean.matches(BENEFIT_EXPRESSION);
	}

	private static String register(String text) {
		String clean = text.replaceAll(SENTENCE_END, "");
		if (FORMAL_ENDINGS.stream().anyMatch(clean::endsWith)) return "습니다체";
		if (CASUAL_ENDINGS.stream().anyMatch(clean::endsWith)) return "해요체";
		return "명사형";
	}

	/** 표지 후보가 표지 안이나 장점 카드에 반복을 만드는지 검사한다. */
	public static boolean repeatsCover(CopyResult copy) {
		return repetitions(copy, null).stream().anyMatch(p -> p.card() == 1 || p.rule() == CopyRule.COVER_REPEAT);
	}
}
