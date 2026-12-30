package app.adcheck.page.application;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;

import app.adcheck.catalog.application.api.ProductSheet;
import app.adcheck.catalog.application.api.ProductSheet.RetiredFact;
import app.adcheck.page.domain.Fact;
import app.adcheck.page.domain.Grounds;
import app.adcheck.page.domain.NumericCitations;
import app.adcheck.page.domain.PageAssembly;
import app.adcheck.page.domain.PageDraft;
import app.adcheck.page.domain.PageKind;
import app.adcheck.page.domain.PageLanguage;
import app.adcheck.page.domain.PageOptions;
import app.adcheck.page.domain.PageReport;
import app.adcheck.page.domain.PageRules;
import app.adcheck.page.domain.RetiredValue;
import app.adcheck.shared.domain.wording.MedicalWords;

/**
 * 제품 재료(catalog의 ProductSheet)를 글 검수에 쓰는 값으로 바꾼다. 제작과 고치기가 같은 근거로 검수하게 한 곳에 둔다.
 *
 * @param context 고른 사실만 남긴 재료. AI에는 이것을 준다
 */
public record PageMaterials(ProductSheet context, Grounds grounds, PageAssembly.Product product) {

	public static PageMaterials of(ProductSheet ctx, PageOptions options) {
		return of(ctx, options, List.of());
	}

	/**
	 * @param ctx     제품의 재료 (사실은 확정된 것만 들어 있다)
	 * @param retired 새 값으로 바뀐 이전 값. 글에 남아 있으면 검수에서 걸린다
	 */
	public static PageMaterials of(ProductSheet ctx, PageOptions options, List<RetiredFact> retired) {
		// 사실을 골랐으면 고른 것만 AI에 주고, 검수도 고른 사실로 한다. 고르지 않았으면 확정 전부
		// 고른 사실이 새 값으로 바뀌었으면 그 새 값도 고른 것으로 친다
		var picked = new HashSet<>(options.factCodes());
		retired.stream().filter(r -> r.current() != null && picked.contains(r.old().code())).forEach(r -> picked.add(r.current().code()));
		var chosen = picked.isEmpty() ? ctx.facts() : ctx.facts().stream().filter(f -> picked.contains(f.code())).toList();
		var narrowed = new ProductSheet(ctx.brand(), ctx.product(), chosen, ctx.photos());
		var p = ctx.product();
		var texts = new ArrayList<String>();
		texts.add(p.name());
		texts.add(p.price());
		texts.add(p.displayPrice());
		p.specs().lines().forEach(line -> texts.add(line.label() + " " + line.value()));
		// 사용자가 꼭 넣으라고 직접 적은 내용은 사용자가 책임지는 글이라 숫자 대조에서 근거로 친다
		texts.add(options.mustInclude());
		var facts = new ArrayList<>(chosen.stream().map(f -> new Fact(f.code(), f.content(), f.evidence())).toList());
		// 이전 번호로도 대조할 수 있게 만든 사본이 원재료·영양정보에 중복으로 실리지 않게 한다.
		var product = new PageAssembly.Product(p.name(), p.displayPrice(), p.salesUrl(), p.specs(), facts);
		// 이미 만든 글은 이전 값의 번호를 근거로 달고 있다. 그 번호는 지금 값을 가리키게 해서,
		// 글의 숫자만 새 값으로 고치면 통과하게 한다 (없는 번호로 막혀 고칠 길이 없어지지 않게)
		for (RetiredFact r : retired) {
			var now = r.current();
			if (now == null || chosen.stream().noneMatch(f -> f.code().equals(now.code()))) continue;
			if (facts.stream().noneMatch(f -> f.code().equals(r.old().code()))) facts.add(new Fact(r.old().code(), now.content(), now.evidence()));
		}
		var old = retired.stream().map(r -> new RetiredValue(r.old().content(), r.current() == null ? null : r.current().content())).toList();
		var grounds = new Grounds(facts, texts, old, options.notices(), product, options.layout().checksFood(p.line()));
		return new PageMaterials(narrowed, grounds, product);
	}

	/** 블로그는 분석 중인 사진을 기다리거나 분석을 새로 요청하지 않는다. */
	static List<ProductSheet.Photo> photos(ProductSheet context, PageKind kind) {
		return kind.rendered() ? context.photos() : context.photos().stream().filter(p -> !p.needsAnalysis()).toList();
	}

	public List<UUID> photoIds(PageKind kind) {
		return photos(context, kind).stream().map(ProductSheet.Photo::id).toList();
	}

	public PageDraft correctCitations(PageDraft draft, String locale) {
		return new NumericCitations(PageLanguage.of(locale).numbers(), grounds).correct(draft);
	}

	/** 규칙 검수: 브랜드 금지 표현과 질병·치료 표현 목록을 함께 넘긴다 */
	public PageReport check(PageDraft draft, String locale) {
		return new PageRules(PageLanguage.of(locale)).check(draft, grounds, context.brand().forbiddenTerms(),
				MedicalWords::in);
	}

	public String color() {
		return context.brand().color();
	}
}
