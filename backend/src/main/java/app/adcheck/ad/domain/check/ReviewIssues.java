package app.adcheck.ad.domain.check;

import java.util.List;

import app.adcheck.ad.domain.CopyResult;
import app.adcheck.ad.domain.Genre;
import app.adcheck.ad.domain.context.AdContext;

/** AI 검수 지적에서 실제 문제와 해당 칸을 고른다. */
public final class ReviewIssues {
	private ReviewIssues() {}
	private static final List<String> GENERAL_EXPRESSION_RULES = List.of("브랜드 정보에 없는 사실", "근거 없는 효능", "거짓·과장");

	public static List<Problem> select(List<Problem> issues, CopyResult copy, AdContext ctx, Genre genre) {
		return issues.stream()
				.filter(i -> !generalExpression(i, genre, ctx))
				.filter(i -> !notAProblem(i.ruleLabel(), i.reason()) && !onlyNames(i.text(), ctx))
				.map(i -> new Problem(i.kind(), i.card(),
						i.card() > 0 ? i.slot() : locate(i.slot(), i.text(), copy), i.text(),
						i.rule(), i.ruleName(), i.reason(), i.suggestion())).toList();
	}

	/** 검수 AI가 문제 없음을 지적 목록에 넣는 경우가 있다 (rule "해당 없음" 등). 실제 광고에서 이것 때문에 다시 썼다 */
	public static boolean notAProblem(String rule, String reason) {
		String r = rule == null ? "" : rule.replaceAll("\\s", "");
		return r.equals("해당없음") || r.equals("없음") || r.equals("문제없음") || r.equalsIgnoreCase("none")
				|| (reason != null && reason.replaceAll("\\s", "").startsWith("문제없"));
	}

	/**
	 * 지적된 문장이 브랜드명·제품명뿐이면 지적이 아니다. 사용자가 등록한 이름이라 사실로 인정하는데,
	 * 검수 AI가 제품명("코튼 필드 하프 코트")을 근거 없는 사실로 잡은 적이 있다.
	 */
	public static boolean onlyNames(String text, AdContext ctx) {
		if (text == null || text.isBlank()) return false;
		String t = bare(text);
		String brand = ctx.brand() == null ? "" : bare(ctx.brand().name());
		if (!brand.isEmpty()) t = t.replace(brand, "");
		if (t.isEmpty()) return true;
		String product = ctx.product() == null || ctx.product().name() == null ? "" : bare(ctx.product().name());
		return t.length() >= 2 && product.contains(t);
	}

	private static boolean generalExpression(Problem issue, Genre genre, AdContext ctx) {
		if (ComplianceProfile.cosmetics(genre, ctx) || ComplianceProfile.food(genre, ctx)
				|| issue.text() == null || issue.text().isBlank()) return false;
		String rule = issue.ruleLabel() == null ? "" : issue.ruleLabel();
		return GENERAL_EXPRESSION_RULES.stream().anyMatch(rule::contains)
				&& !ConcreteClaims.requiresEvidence(issue.text())
				&& (issue.reason() == null || !issue.reason().matches("(?s).*(?:소재|수치|인증|특허|수상|판매량|사실과 반대|사실과 다르|사실 불일치).*"));
	}

	private static String bare(String s) {
		return s == null ? "" : s.replaceAll("[\\s\\p{Punct}·()（）\\[\\]]", "");
	}

	/**
	 * 카드 번호가 없는 지적(AI가 card에 0이나 "캡션"을 쓰기도 한다)이 캡션인지 해시태그인지 정한다.
	 * 칸 이름이 분명하지 않으면 문제 문장에 해시태그가 들어 있는지로 판단하고, 아니면 캡션으로 본다.
	 */
	public static String locate(String slot, String text, CopyResult copy) {
		String s = slot == null ? "" : slot.strip().toLowerCase();
		if (s.startsWith("hashtag") || s.contains("해시태그") || s.equals("tags")) return "hashtags";
		if (s.equals("caption") || s.contains("캡션")) return "caption";
		if (text != null) {
			if (text.contains("#")) return "hashtags";
			for (String tag : copy.hashtags()) {
				String bare = tag.startsWith("#") ? tag.substring(1) : tag;
				if (!bare.isBlank() && text.contains(bare) && (copy.caption() == null || !copy.caption().contains(text.strip()))) {
					return "hashtags";
				}
			}
		}
		return "caption";
	}

}
