package app.briefly.page.application;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import app.briefly.ad.domain.check.ComplianceRules;
import app.briefly.ad.domain.context.AdContext;
import app.briefly.ad.domain.context.AdPhoto;
import app.briefly.ad.domain.context.RetiredFact;
import app.briefly.page.domain.Fact;
import app.briefly.page.domain.Grounds;
import app.briefly.page.domain.PageAssembly;
import app.briefly.page.domain.PageDraft;
import app.briefly.page.domain.PageLanguage;
import app.briefly.page.domain.PageOptions;
import app.briefly.page.domain.PageReport;
import app.briefly.page.domain.PageRules;
import app.briefly.page.domain.RetiredValue;

/**
 * 광고 재료(AdContext)를 글 검수에 쓰는 값으로 바꾼다. 제작과 고치기가 같은 근거로 검수하게 한 곳에 둔다.
 *
 * @param context 고른 사실만 남긴 재료. AI에는 이것을 준다
 */
public record PageMaterials(AdContext context, Grounds grounds, PageAssembly.Product product) {

	public static PageMaterials of(AdContext ctx, PageOptions options) {
		return of(ctx, options, List.of());
	}

	/**
	 * @param ctx     제품의 재료 (사실은 확정된 것만 들어 있다)
	 * @param retired 새 값으로 바뀐 이전 값. 글에 남아 있으면 검수에서 걸린다
	 */
	public static PageMaterials of(AdContext ctx, PageOptions options, List<RetiredFact> retired) {
		// 사실을 골랐으면 고른 것만 AI에 주고, 검수도 고른 사실로 한다. 고르지 않았으면 확정 전부
		var chosen = options.factCodes().isEmpty() ? ctx.facts()
				: ctx.facts().stream().filter(f -> options.factCodes().contains(f.code())).toList();
		var narrowed = new AdContext(ctx.brand(), ctx.product(), chosen, ctx.assets(), ctx.products(), ctx.materials());
		var p = ctx.product();
		var texts = new ArrayList<String>();
		texts.add(p.name());
		texts.add(p.price());
		texts.add(p.displayPrice());
		p.specs().lines().forEach(line -> texts.add(line.label() + " " + line.value()));
		// 사용자가 꼭 넣으라고 직접 적은 내용은 사용자가 책임지는 글이라 숫자 대조에서 근거로 친다
		texts.add(options.mustInclude());
		var facts = chosen.stream().map(f -> new Fact(f.code(), f.content(), f.evidence())).toList();
		var old = retired.stream().map(r -> new RetiredValue(r.old().content(), r.current() == null ? null : r.current().content())).toList();
		return new PageMaterials(narrowed, new Grounds(facts, texts, old, options.notices()),
				new PageAssembly.Product(p.name(), p.displayPrice(), p.salesUrl(), p.specs()));
	}

	public List<UUID> photoIds() {
		return context.photos().stream().map(AdPhoto::id).toList();
	}

	/** 규칙 검수: 브랜드 금지 표현과 질병·치료 표현 목록을 함께 넘긴다 */
	public PageReport check(PageDraft draft, String locale) {
		return new PageRules(PageLanguage.of(locale)).check(draft, grounds, context.brand().forbiddenTerms(),
				ComplianceRules::medicalTerms);
	}

	public String color() {
		var design = context.brand().design();
		return design == null ? null : design.primaryColor();
	}
}
