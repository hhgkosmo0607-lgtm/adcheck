package app.briefly.ad.domain.check;

import java.util.LinkedHashSet;
import java.util.List;

import app.briefly.ad.domain.Brief;
import app.briefly.ad.domain.CopyNotice;
import app.briefly.ad.domain.CopyResult;
import app.briefly.ad.domain.context.AdContext;

/**
 * 고치기 횟수를 다 쓴 문안을 실패 대신 완성한다. 남은 문제마다 {@link Fallback} 정책대로 코드가 고치고 (AI를 부르지 않는다),
 * 고친 곳·뺀 카드·확인이 필요한 곳을 안내({@link CopyNotice})로 남긴다. 고칠 수 없으면 쉬운 말로 {@link Incomplete}.
 */
public final class CopyFallback {

	/** 고친 뒤 다시 검사하는 횟수. 한 번 고친 칸이 다른 규칙에 걸려도 몇 번 더 정리한다 */
	private static final int ROUNDS = 6;

	/** @param brief 특징 카드를 뺐으면 그 카드를 뺀 규격의 브리프 */
	public record Completed(CopyResult copy, Brief brief, List<CopyNotice> notices) {
		public Completed {
			notices = List.copyOf(notices);
		}
	}

	/** 코드로도 완성할 수 없음. 메시지는 사용자에게 그대로 보인다. */
	public static final class Incomplete extends RuntimeException {
		public Incomplete(String message) {
			super(message);
		}
	}

	private CopyFallback() {}

	public static Completed complete(CopyResult copy, Brief brief, AdContext ctx, List<Problem> found) {
		return complete(copy, brief, ctx, found, List.of());
	}

	/**
	 * @param found   마지막 시도에서 남은 문제 (AI 검수 지적 포함). 자동 검사·규칙 검수는 여기서 다시 돌린다
	 * @param earlier 앞서 남긴 안내. 이어서 쌓는다
	 */
	public static Completed complete(CopyResult copy, Brief brief, AdContext ctx, List<Problem> found, List<CopyNotice> earlier) {
		var run = new FallbackEdits(copy, brief, ctx, earlier);
		var problems = problems(run.state(), ctx, found);
		for (int round = 0; round < ROUNDS && !problems.isEmpty(); round++) {
			var before = run.state();
			run.applyAll(problems);
			problems = problems(run.state(), ctx, List.of());
			if (run.state().equals(before)) break;
		}
		if (!problems.isEmpty()) throw new Incomplete(Fallback.of(problems.getFirst()).failure());
		return run.completed();
	}

	/** 자동 검사·규칙 검수는 지금 문안으로 다시 돌리고, 넘겨받은 것 중에는 AI 검수 지적만 더한다 */
	private static List<Problem> problems(FallbackEdits.State state, AdContext ctx, List<Problem> extra) {
		var out = new LinkedHashSet<>(extra.stream().filter(p -> p.kind() == Problem.Kind.COMPLIANCE).toList());
		out.addAll(CopyValidator.validate(state.copy(), state.brief(), ctx));
		out.addAll(ComplianceRules.check(state.copy().reviewCopy(), ctx, state.brief().genre()));
		return List.copyOf(out);
	}

	/** 칸 길이에 맞게 자른다. 문장 끝이나 띄어쓰기에서 자를 수 있으면 거기서 자른다. */
	public static String shorten(String text, int max) {
		if (text == null) return null;
		text = text.strip();
		if (CopyValidator.length(text) <= max) return text;
		var points = text.codePoints().limit(max).toArray();
		String cut = new String(points, 0, points.length);
		if (Character.isWhitespace(text.codePointAt(cut.length()))) return cut.strip();
		int end = -1;
		for (String mark : List.of(". ", "! ", "? ", "\n")) end = Math.max(end, cut.lastIndexOf(mark));
		if (end >= cut.length() / 2) return cut.substring(0, end + 1).strip();
		int space = cut.lastIndexOf(' ');
		if (space >= cut.length() / 2) return cut.substring(0, space).replaceAll("[,·\\s]+$", "");
		return cut.strip();
	}

}
