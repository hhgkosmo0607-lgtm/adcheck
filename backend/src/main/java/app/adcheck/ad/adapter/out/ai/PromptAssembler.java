package app.adcheck.ad.adapter.out.ai;

import static app.adcheck.ad.adapter.out.ai.AdContextText.factLines;
import static app.adcheck.ad.adapter.out.ai.AdContextText.productLines;
import static app.adcheck.ad.adapter.out.ai.AdContextText.toneLine;
import static app.adcheck.ad.adapter.out.ai.PromptText.joinOrNone;
import static app.adcheck.ad.adapter.out.ai.PromptText.orDefault;
import static app.adcheck.ad.adapter.out.ai.PromptText.section;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.core.io.ClassPathResource;

import app.adcheck.ad.domain.Brief;
import app.adcheck.ad.domain.write.CoverHook;
import app.adcheck.ad.domain.CardSpec;
import app.adcheck.ad.domain.TemplateType;
import app.adcheck.ad.domain.check.ComplianceRules;
import app.adcheck.ad.domain.context.AdBrand;
import app.adcheck.ad.domain.context.AdContext;
import app.adcheck.platform.ai.LlmCall;
import app.adcheck.platform.ai.LlmImage;
import app.adcheck.shared.domain.ai.Stage;

/**
 * 프롬프트 조립 (설계서 8장). 요청 문장을 그대로 AI에 넣지 않고, 정해진 템플릿에 브리프·브랜드 정보·카드 틀 규격을 끼운다.
 * 시스템 프롬프트(규칙)는 prompts/{version}/{stage}.md 에 버전별로 있다.
 */
public class PromptAssembler {

	private final String version;

	public PromptAssembler() { this("v2"); }

	public PromptAssembler(String version) {
		if (!List.of("v1", "v2").contains(version)) throw new IllegalArgumentException("지시문 버전은 v1 또는 v2로 골라주세요");
		this.version = version;
	}

	private final Map<String, String> cache = new ConcurrentHashMap<>();

	public LlmCall brief(String rawText, AdContext ctx) {
		var u = new StringBuilder();
		section(u, "사실 목록", factLines(ctx.facts()));
		section(u, "요청 문장", rawText);
		return LlmCall.json(Stage.BRIEF, system("brief"), u.toString());
	}

	public LlmCall plan(Brief brief, AdContext ctx) {
		var u = new StringBuilder();
		AdContextText.common(u, brief, ctx, system(brief.genre().guideName()), Stage.PLAN);
		u.append("\n위 카드 틀의 카드 수(").append(brief.specs().size()).append("장)와 순서대로 기획하세요.\n");
		return LlmCall.json(Stage.PLAN, system("plan"), u.toString());
	}

	public LlmCall copy(Brief brief, AdContext ctx, String planJson, List<String> feedback) {
		var u = new StringBuilder();
		if (brief.template().writesCardCopy()) {
			AdContextText.common(u, brief, ctx, system(brief.genre().guideName()), Stage.COPY);
			section(u, "기획", planJson);
            if (version.equals("v2")) {
                section(u, "표지 후보 패턴", CoverHook.instructions());
                section(u, "타깃 상황 힌트", brief.targetDisplay(ctx.target())
                        + "\n이 대상의 구체적인 생활 장면에 질문으로 말 건다. 실제 사용 사례·효능으로 단정하지 않는다.");
            }
		} else {
			section(u, "브랜드·제품", productLines(ctx));
			section(u, "사실 목록 (근거 있는 사실만 쓴다)", factLines(ctx.facts()));
            AdContextText.materials(u, ctx);
			section(u, "말투", toneLine(brief.tone(), ctx.brand().tone(), brief.look()));
			section(u, "타깃", brief.targetDisplay(ctx.target()));
			section(u, "참고 사항", joinOrNone(AdContextText.userNotes(brief.notes())));
			section(u, "브랜드 금지 표현", joinOrNone(ctx.brand().forbiddenTerms()));
		}
		if (feedback != null && !feedback.isEmpty()) {
			section(u, "이전 결과에서 고쳐야 할 점 (반드시 반영)", String.join("\n", feedback.stream().map(f -> "- " + f).toList()));
		}
		return new LlmCall(Stage.COPY, system(brief.template().writesCardCopy() ? "copy" : "caption-only"), u.toString(), true, 0.7);
	}

	/** 카드 하나만 다시 쓰기. 지시문은 카피와 같고, 나머지 카드는 그대로 둔 채 그 카드만 고친다. */
	public LlmCall rewrite(Brief brief, AdContext ctx, String copyJson, int card, String role, String instruction,
			List<String> feedback) {
		var u = new StringBuilder();
		AdContextText.common(u, brief, ctx, system(brief.genre().guideName()), Stage.COPY);
		section(u, "지금 카피 (이 중 한 카드만 고친다)", copyJson);
		section(u, "고칠 카드", card + "번 (" + role + ")\n사용자 요청: " + (instruction == null || instruction.isBlank()
				? "더 좋게 다시 써주세요" : instruction.strip()));
		if (feedback != null && !feedback.isEmpty()) {
			section(u, "이전 결과에서 고쳐야 할 점 (반드시 반영)", String.join("\n", feedback.stream().map(f -> "- " + f).toList()));
		}
		section(u, "출력", "상투어·권유·본문 끝맺음 반복을 피하고 쓰는 사람 입장에서 쓴다. 고친 카드 하나만 JSON 객체로: {\"index\": " + card + ", \"role\": \"" + role
				+ "\", \"slots\": [{\"name\": \"...\", \"text\": \"...\", \"factIds\": [], \"generalKnowledge\": false}]}. "
				+ "칸 이름·글자 수·사실 번호 규칙은 그대로 지킨다.");
		return new LlmCall(Stage.COPY, system(brief.template().writesCardCopy() ? "copy" : "caption-only"), u.toString(), true, 0.7);
	}

	/**
	 * 검수에 걸린 칸만 고치기. 전체를 다시 쓰면 같은 실수를 되풀이하는 경우가 많아, 지적된 칸만 바꾸게 한다.
	 *
	 * @param lines  고칠 칸: 카드·칸·최대 글자 수·지금 문장·지적 이유
	 * @param avoid  이번 광고에서 지금까지 지적된 표현 (다시 쓰지 않게)
	 */
	public LlmCall fix(Brief brief, AdContext ctx, String copyJson, List<String> lines, List<String> avoid) {
		var u = new StringBuilder();
		section(u, "브랜드·제품 (사실로 인정)", productLines(ctx));
		section(u, "사실 목록 (제품 사실은 이것만 쓴다)", factLines(ctx.facts()));
		section(u, "브랜드 금지 표현", joinOrNone(ctx.brand().forbiddenTerms()));
		section(u, "말투", toneLine(brief.tone(), ctx.brand().tone(), brief.look()));
		section(u, "지금 카피 (참고용, 지적된 칸만 고친다)", copyJson);
		if (brief.look().creativeChoice() != null) section(u, "선택한 광고 방향", AdContextText.creativeInstructions(brief));
		AdContextText.mixed(u, brief);
		section(u, "고칠 칸", String.join("\n", lines));
		section(u, "이전에 지적된 표현 (다시 쓰지 않는다)", avoid.isEmpty() ? "없음"
				: String.join("\n", avoid.stream().map(a -> "- " + a).toList()));
		return new LlmCall(Stage.COPY, system("fix"), u.toString(), true, 0.3);
	}

	/** 글자 수를 넘긴 칸만 줄이기. 각 줄: 카드·칸·최대 글자 수·지금 문장 */
	public LlmCall shorten(List<String> lines) {
		var u = new StringBuilder();
		section(u, "줄일 문장", String.join("\n", lines));
		return new LlmCall(Stage.COPY, system("shorten"), u.toString(), true, 0.3);
	}

	/** 장점 찾기 (간편 모드). 사진은 호출하는 쪽에서 붙인다. */

	public LlmCall review(Brief brief, AdContext ctx, String copyJson) {
		var u = new StringBuilder();
		// 브랜드가 일반으로 등록돼도 장르별 검수 기준을 적용한다.
		section(u, "품목 분류", ComplianceRules.cosmetics(brief.genre(), ctx) ? AdBrand.Category.COSMETICS.label()
				: ComplianceRules.food(brief.genre(), ctx) ? AdBrand.Category.FOOD.label() : ctx.brand().category().label());
		if (ComplianceRules.food(brief.genre(), ctx))
			section(u, "일반 식품 추가 기준", "질병 예방·치료나 건강기능식품·약으로 오인할 표현을 지적한다. 면역력 강화, 혈당 개선, 다이어트 효과, 살 빠지는 등의 우회 표현도 확인한다.");
		// 제품명(용량·규격 포함)·가격은 사용자가 등록한 정보라 사실로 인정한다. 빠뜨리면 검수가 이를 "근거 없는 사실"로 잘못 잡는다
		section(u, "브랜드·제품 정보 (사실로 인정)", productLines(ctx));
		section(u, "사실 목록 (장점은 이 안에 있는 것만 사실로 인정)", factLines(ctx.facts()));
		section(u, "브랜드 금지 표현", joinOrNone(ctx.brand().forbiddenTerms()));
		if (brief.look().creativeChoice() != null) section(u, "선택한 광고 방향과 필수 표시", AdContextText.creativeInstructions(brief, Stage.REVIEW));
		AdContextText.mixed(u, brief);
		section(u, "검사할 카피", copyJson);
		return new LlmCall(Stage.REVIEW, system("review"), u.toString(), true, 0.0);
	}

    /** 후보를 독립된 표지로 한 번에 검사한다. 카드 번호는 후보 번호다. */
    public LlmCall reviewCovers(Brief brief, AdContext ctx, String coversJson) {
        var base = review(brief, ctx, coversJson);
        return new LlmCall(Stage.REVIEW, base.system(), base.user()
                + "\n위 cards는 연속된 광고가 아니라 서로 독립된 표지 후보다. 카드 번호는 후보 번호다. "
                + "각 제목·부제가 근거 사실의 뜻·숫자·범위를 지키는지와 법규를 검사한다. "
                + "없는 캡션·구매 안내·카드 흐름·후기 출처는 요구하지 않는다. 문제는 해당 후보의 card 번호로 반환한다.", true, 0.0);
    }

	/**
	 * 카드 디자인. cards는 카드별 역할·문장·사진 정보 (CardDesigner가 만든다). previous·feedback이 있으면 고치기.
	 * images는 카드 사진 (카드 순서대로, 화면 캡처 포함).
	 */
	public LlmCall design(Brief brief, AdContext ctx, String cards, String previous, List<String> feedback,
			List<LlmImage> images) {
		var u = new StringBuilder();
		AdBrand b = ctx.brand();
		String color = brief.look() != null && brief.look().color() != null ? brief.look().color()
				: b.design() == null ? null : b.design().primaryColor();
		section(u, "광고", """
				장르: %s
				브랜드명: %s
				브랜드 색: %s
				브랜드 성격: %s""".formatted(brief.genre().label(), b.name(),
				color == null ? "정하지 않음 (사진에 어울리게 고른다)" : color,
				orDefault(brief.tone(), b.tone() == null ? null : b.tone().personality())));
		if (brief.look().creativeChoice() != null) section(u, "선택한 광고 방향", AdContextText.creativeInstructions(brief, Stage.DESIGN));
		String mood = brief.look().cardStyle() == null ? "" : brief.look().cardStyle().designBrief();
		if (!mood.isEmpty()) section(u, "카드 분위기 (참고. 광고 옵션·규칙이 먼저)", mood);
		section(u, "카드", cards);
		if (previous != null) section(u, "이전 디자인 (이것을 고친다)", previous);
		if (feedback != null && !feedback.isEmpty()) section(u, "고칠 점", String.join("\n", feedback));
		return new LlmCall(Stage.DESIGN, system("design"), u.toString(), true, 0.7, images);
	}

	/** 사진 고르기 지시문. 사용자 메시지(카드·사진 목록)는 PhotoPlanner가 만든다. */
	public String photoSystem() {
		return system("photo");
	}

	public static String templateSpec(TemplateType t, List<CardSpec> specs) {
		return TemplateSpecText.templateSpec(t, specs);
	}

	private String system(String stage) {
		return cache.computeIfAbsent(stage, s -> {
			try {
				return new ClassPathResource("prompts/" + version + "/" + s + ".md")
						.getContentAsString(StandardCharsets.UTF_8);
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
		});
	}
}
