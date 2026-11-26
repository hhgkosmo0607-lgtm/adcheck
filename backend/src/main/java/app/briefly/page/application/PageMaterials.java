package app.briefly.page.application;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import app.briefly.ad.domain.check.ComplianceRules;
import app.briefly.ad.domain.context.AdContext;
import app.briefly.ad.domain.context.AdPhoto;
import app.briefly.page.domain.Fact;
import app.briefly.page.domain.Grounds;
import app.briefly.page.domain.PageAssembly;
import app.briefly.page.domain.PageDraft;
import app.briefly.page.domain.PageLanguage;
import app.briefly.page.domain.PageOptions;
import app.briefly.page.domain.PageReport;
import app.briefly.page.domain.PageRules;

/** 광고 재료(AdContext)를 글 검수에 쓰는 값으로 바꾼다. 제작과 고치기가 같은 근거로 검수하게 한 곳에 둔다. */
public record PageMaterials(AdContext context, Grounds grounds, PageAssembly.Product product) {

	public static PageMaterials of(AdContext ctx, PageOptions options) {
		var p = ctx.product();
		var texts = new ArrayList<String>();
		texts.add(p.name());
		texts.add(p.price());
		texts.add(p.displayPrice());
		p.specs().lines().forEach(line -> texts.add(line.label() + " " + line.value()));
		// 사용자가 꼭 넣으라고 직접 적은 내용은 사용자가 책임지는 글이라 숫자 대조에서 근거로 친다
		texts.add(options.mustInclude());
		var facts = ctx.facts().stream().map(f -> new Fact(f.code(), f.content(), f.evidence())).toList();
		return new PageMaterials(ctx, new Grounds(facts, texts),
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
