package app.adcheck.page.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import app.adcheck.shared.domain.number.NumberReader;

/**
 * 사실 잠금: AI가 쓴 글에서 근거 사실이 받쳐 주는 블록만 남긴다. 뺀 블록은 이유와 함께 돌려준다.
 * 제품 정보로 코드가 채운 구역(상세 정보·구매 안내)은 보지 않는다.
 */
public final class FactLock {

	/** 잠금 결과: 남긴 글과 뺀 글 */
	public record Locked(PageDraft draft, List<Dropped> dropped) {
		public Locked {
			dropped = dropped == null ? List.of() : List.copyOf(dropped);
		}
	}

	private final NumberReader numbers;
	private final Lexicon words;

	public FactLock(PageLanguage language) {
		this.numbers = language.numbers();
		this.words = language.words();
	}

	/**
	 * @param fallbackTitle 제목이 사실과 맞지 않을 때 대신 쓸 제목 (제품 이름)
	 */
	public Locked lock(PageDraft draft, Grounds grounds, String fallbackTitle) {
		var citations = new NumericCitations(numbers, grounds);
		var dropped = new ArrayList<Dropped>();
		var sections = new ArrayList<Section>();
		for (Section section : draft.sections()) {
			if (section.kind().filledByCode()) {
				sections.add(section);
				continue;
			}
			var kept = new ArrayList<Block>();
			for (Block original : section.blocks()) {
				Block block = citations.correct(original);
				var reason = block.text().isEmpty() ? Optional.of("빈 글입니다") : reason(block, grounds);
				if (reason.isPresent()) dropped.add(new Dropped(block.text(), reason.get()));
				else kept.add(block);
			}
			if (kept.isEmpty()) continue; // 블록이 남지 않은 구역은 제목째 뺀다
			String heading = section.heading();
			var headingReason = heading == null ? Optional.<String>empty() : looseReason(heading, grounds);
			if (headingReason.isPresent()) {
				dropped.add(new Dropped(heading, headingReason.get()));
				heading = null;
			}
			sections.add(section.withBlocks(kept).withHeading(heading));
		}
		String title = draft.title();
		var titleReason = title.isEmpty() ? Optional.<String>empty() : looseReason(title, grounds);
		if (titleReason.isPresent()) {
			dropped.add(new Dropped(title, titleReason.get()));
			title = fallbackTitle;
		}
		if (title.isEmpty()) title = fallbackTitle;
		return new Locked(new PageDraft(title, sections), dropped);
	}

	/** 블록을 빼야 하는 이유. 근거가 받쳐 주면 비어 있다 */
	public Optional<String> reason(Block block, Grounds grounds) {
		for (String id : block.factIds()) {
			if (grounds.fact(id).isEmpty()) return Optional.of("근거 번호 " + id + "가 사실 목록에 없습니다");
		}
		List<Fact> cited = grounds.cited(block.factIds());
		Set<String> product = numbers.values(grounds.productTexts());
		var readings = numbers.checked(block.text());
		var superlatives = words.superlatives(block.text());
		if (block.factIds().isEmpty()) {
			// 주장이 없는 연결 문장은 근거 없이 둔다. 제품 정보(가격·상세 정보)에 있는 숫자는 주장으로 치지 않는다
			var claim = readings.stream().filter(r -> !product.contains(r.key())).map(NumberReader.Reading::text).findFirst()
					.or(() -> superlatives.stream().filter(w -> !grounds.productSays(w)).findFirst()).or(() -> words.claims(block.text()).stream().findFirst());
			if (claim.isPresent()) return Optional.of("숫자·효능·최상급 표현이 있는데 근거 번호가 없습니다: " + claim.get());
			return Optional.empty();
		}
		Set<String> allowed = numbers.values(cited.stream().map(Fact::text).toList());
		for (var reading : readings) {
			if (!allowed.contains(reading.key()) && !product.contains(reading.key()))
				return Optional.of("근거 사실에 없는 숫자입니다: " + reading.text());
		}
		for (String word : superlatives) {
			if (!grounds.productSays(word) && cited.stream().noneMatch(f -> f.content().contains(word))) return Optional.of("근거 없는 최상급 표현입니다: " + word);
		}
		return Optional.empty();
	}

	/** 제목·구역 제목은 근거 번호가 없으므로 사실 목록 전체와 대조한다 */
	private Optional<String> looseReason(String text, Grounds grounds) {
		Set<String> allowed = numbers.values(grounds.facts().stream().map(Fact::text).toList());
		Set<String> product = numbers.values(grounds.productTexts());
		for (var reading : numbers.checked(text)) {
			if (!allowed.contains(reading.key()) && !product.contains(reading.key()))
				return Optional.of("사실 목록에 없는 숫자입니다: " + reading.text());
		}
		for (String word : words.superlatives(text)) {
			if (!grounds.productSays(word) && grounds.facts().stream().noneMatch(f -> f.content().contains(word))) return Optional.of("근거 없는 최상급 표현입니다: " + word);
		}
		return Optional.empty();
	}

	/**
	 * 검수에 걸린 곳을 뺀다: 블록은 지우고, 구역 제목은 비우고, 제목은 대신 쓸 제목으로 바꾼다.
	 * 다시 쓰게 해도 걸린 블록을 정리할 때 쓴다. 코드가 채운 구역은 건드리지 않는다.
	 */
	public static Locked dropFailed(PageDraft draft, PageReport report, String fallbackTitle) {
		var dropped = new ArrayList<Dropped>();
		var sections = new ArrayList<Section>();
		String title = draft.title();
		for (Finding f : report.failures()) {
			if (f.sectionIndex() < 0 && f.found() != null && !title.isEmpty() && !title.equals(fallbackTitle)) {
				dropped.add(new Dropped(title, f.message()));
				title = fallbackTitle;
			}
		}
		for (int s = 0; s < draft.sections().size(); s++) {
			Section section = draft.sections().get(s);
			if (section.kind().filledByCode()) {
				// 코드가 옮긴 구역은 빼지 않는다. 걸린 지적은 실패로 남아 셀러가 원본이나 금지 표현을 고친다
				sections.add(section);
				continue;
			}
			int at = s;
			var kept = new ArrayList<Block>();
			for (int b = 0; b < section.blocks().size(); b++) {
				int blockAt = b;
				var hit = report.failures().stream().filter(f -> f.sectionIndex() == at && f.blockIndex() == blockAt).findFirst();
				if (hit.isPresent()) dropped.add(new Dropped(section.blocks().get(b).text(), hit.get().message()));
				else kept.add(section.blocks().get(b));
			}
			if (kept.isEmpty()) continue;
			var headingHit = report.failures().stream()
					.filter(f -> f.sectionIndex() == at && f.blockIndex() < 0 && f.found() != null).findFirst();
			if (headingHit.isPresent() && section.heading() != null) {
				dropped.add(new Dropped(section.heading(), headingHit.get().message()));
				section = section.withHeading(null);
			}
			sections.add(section.withBlocks(kept));
		}
		return new Locked(new PageDraft(title, sections), dropped);
	}
}
