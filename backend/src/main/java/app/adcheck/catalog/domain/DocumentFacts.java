package app.adcheck.catalog.domain;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

import app.adcheck.shared.domain.number.NumberReader;

/**
 * 문서에서 사실 뽑기의 규칙: 쪽을 AI에 보낼 묶음으로 나누고, AI가 낸 후보 중 문서가 실제로 말한 것만 남긴다.
 * 남기는 조건: 인용이 그 쪽 원문에 실제로 있고(띄어쓰기 무시), 문장의 숫자가 모두 인용 안에 있다.
 */
public final class DocumentFacts {

	/** 한 묶음에 넣는 글자 수 */
	public static final int CHUNK_CHARS = 12_000;
	/** AI에 보내는 묶음 수. 넘는 쪽은 못 읽은 쪽으로 센다 */
	public static final int MAX_CHUNKS = 5;
	static final int MIN_QUOTE = 4;
	static final int MAX_QUOTE = 300;
	/** 사실 한 줄의 길이 한도 (직접 입력과 같다) */
	static final int MAX_CONTENT = 200;

	/**
	 * 문서의 한 쪽.
	 *
	 * @param locator "3쪽", "슬라이드 2", "시트 가격표", "본문"
	 */
	public record Page(String locator, String text) {
	}

	/** AI가 낸 후보: 사실 문장, 원문 인용, 인용이 있는 쪽 */
	public record Proposal(String statement, String quote, String locator) {
	}

	/** 검증을 통과한 후보 */
	public record Kept(String content, String quote, String locator) {
	}

	private final NumberReader numbers;

	public DocumentFacts(NumberReader numbers) {
		this.numbers = numbers;
	}

	/** 쪽을 차례로 담아 CHUNK_CHARS를 넘으면 다음 묶음으로 넘긴다. 한 쪽이 한도보다 길면 앞부분만 보낸다 */
	public static List<List<Page>> chunks(List<Page> pages) {
		var chunks = new ArrayList<List<Page>>();
		var current = new ArrayList<Page>();
		int size = 0;
		for (Page page : pages) {
			if (!current.isEmpty() && size + page.text().length() > CHUNK_CHARS) {
				chunks.add(List.copyOf(current));
				current = new ArrayList<>();
				size = 0;
			}
			String text = page.text().length() > CHUNK_CHARS ? page.text().substring(0, CHUNK_CHARS) : page.text();
			current.add(new Page(page.locator(), text));
			size += text.length();
		}
		if (!current.isEmpty()) chunks.add(List.copyOf(current));
		return chunks;
	}

	/** 쪽 위치 → 원문 (인용 대조용) */
	public static Map<String, String> byLocator(List<Page> pages) {
		var out = new HashMap<String, String>();
		pages.forEach(p -> out.merge(p.locator(), p.text(), (a, b) -> a + "\n" + b));
		return out;
	}

	/**
	 * 후보 하나를 남길지 정한다.
	 *
	 * @param seen 이미 있는 사실 내용(비교용으로 줄인 글). 남긴 후보는 여기에 더해 같은 내용이 두 번 들어가지 않게 한다
	 * @return 남길 후보. 버리면 비어 있다
	 */
	public Optional<Kept> judge(Proposal proposal, Map<String, String> pageText, Set<String> seen) {
		if (proposal == null || proposal.statement() == null || proposal.quote() == null) return Optional.empty();
		String statement = proposal.statement().replaceAll("\\s+", " ").strip();
		String quote = proposal.quote().strip();
		String locator = proposal.locator() == null ? "" : proposal.locator().strip();
		if (statement.isEmpty() || statement.length() > MAX_CONTENT || squash(quote).length() < MIN_QUOTE) return Optional.empty();
		// 인용이 그 쪽 원문에 없으면 AI가 지어낸 것으로 본다
		String page = pageText.get(locator);
		if (page == null || !squash(page).contains(squash(quote))) return Optional.empty();
		// 문장의 숫자는 모두 인용 안에 있어야 한다
		Set<String> quoted = numbers.values(List.of(quote));
		if (numbers.checked(statement).stream().anyMatch(r -> !quoted.contains(r.key()))) return Optional.empty();
		if (!seen.add(squash(statement))) return Optional.empty();
		return Optional.of(new Kept(statement, quote.length() > MAX_QUOTE ? quote.substring(0, MAX_QUOTE) : quote, locator));
	}

	private static final Pattern PRICE_WORD = Pattern.compile("가격|판매가|정가|소비자가|단가");
	private static final Pattern WON = Pattern.compile("(\\d{1,3}(?:,\\d{3})+|\\d+)\\s*원");

	/**
	 * 남긴 사실 중 제품 가격으로 쓸 값. 가격을 말하는 사실("가격", "판매가" 등)의 인용에 적힌 원 단위 금액을 그대로 쓴다 ("45,000원").
	 * 가격 사실이 없거나 금액이 둘 이상 섞여 있으면 비어 있다 (어느 값인지 모른다).
	 */
	public static Optional<String> price(List<Kept> facts) {
		for (Kept fact : facts) {
			if (!PRICE_WORD.matcher(fact.content()).find()) continue;
			var amounts = WON.matcher(fact.quote()).results().map(m -> m.group(1) + "원").distinct().toList();
			if (amounts.size() == 1) return Optional.of(amounts.get(0));
		}
		return Optional.empty();
	}

	/** 비교용: 공백을 빼고 소문자로 */
	public static String squash(String text) {
		return text == null ? "" : text.replaceAll("[\\s\\u00a0]+", "").toLowerCase(Locale.ROOT);
	}
}
