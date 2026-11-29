package app.adcheck.catalog.application;

import java.util.UUID;

import app.adcheck.catalog.application.port.ProductStore;
import app.adcheck.catalog.domain.BrandFact;
import app.adcheck.catalog.domain.FactClashes;
import app.adcheck.catalog.domain.Product;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.error.BadRequestException;
import app.adcheck.shared.domain.error.ConflictException;
import app.adcheck.shared.domain.error.NotFoundException;
import app.adcheck.shared.domain.number.KoreanNumbers;

/** 제품 특징의 후보 찾기와 추가·수정·삭제를 맡는다. */
public final class ManageProductFacts {
	private final ProductStore products;
	private final FactFinder factFinder;
	private final FactClashes clashes = new FactClashes(new KoreanNumbers());
	public ManageProductFacts(ProductStore products, FactFinder factFinder) {
		this.products = products;
		this.factFinder = factFinder;
	}

	// ---- 장점 ----

	/** 간편 모드: 판매 페이지·사진에서 장점 후보 찾기. 저장하지 않는다 (고른 것만 장점 추가로 저장). */

	public FactFinder.Found suggestFacts(UserId user, UUID id) {
		return factFinder.find(user, id);
	}

	public BrandFact addFact(UserId user, UUID id, ManageProducts.FactInput input) {
		Product p = require(user, id);
		var source = input.source();
		if (source != null && !source.kind().fromRequest()) throw new BadRequestException("문서에서 온 사실은 문서를 올려서만 만들 수 있어요");
		// 판매 페이지에서 고른 후보는 판매 주소를 출처 이름으로 남긴다
		return products.addFact(user, p, BrandFact.confirmedDraft(input.content().strip(), blankToNull(input.evidence()),
				source == null ? null : source.withPageAddress(p.salesUrl())), null);
	}

	/**
	 * 사실 고치기. 이전 값은 고치지 않는다 (되돌린 뒤 고친다).
	 * 확정 사실의 내용을 바꿔 다른 확정 사실과 값이 달라지면 막는다 (같은 대상에 두 값이 생기지 않게).
	 */
	public void updateFact(UserId user, UUID id, UUID factId, ManageProducts.FactInput input) {
		require(user, id);
		String content = input.content().strip();
		var facts = products.facts(user, id);
		BrandFact fact = facts.stream().filter(f -> f.id().equals(factId)).findFirst().orElseThrow(() -> new NotFoundException("사실"));
		if (fact.retired()) throw new ConflictException("이전 값은 고칠 수 없어요. 되돌린 뒤 고쳐 주세요");
		if (fact.confirmed() && !content.equals(fact.content())) {
			var edited = new BrandFact(fact.id(), fact.code(), content, fact.evidence(), fact.status(), fact.source(), null);
			var found = clashes.of(edited, facts);
			if (!found.isEmpty()) {
				throw new ConflictException("확정된 사실 \"" + found.get(0).current().content()
						+ "\"와 값이 달라요. 그 사실을 먼저 고치거나 지워 주세요");
			}
		}
		if (!products.updateFact(user, id, factId, content, blankToNull(input.evidence()))) {
			throw new NotFoundException("장점");
		}
	}

	public void deleteFact(UserId user, UUID id, UUID factId) {
		if (!products.deleteFact(user, id, factId)) throw new NotFoundException("장점");
	}

	private Product require(UserId user, UUID id) {
		return products.find(user, id).orElseThrow(() -> new NotFoundException("제품"));
	}

	private static String blankToNull(String s) {
		return s == null || s.isBlank() ? null : s.strip();
	}
}
