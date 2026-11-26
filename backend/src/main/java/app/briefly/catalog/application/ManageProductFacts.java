package app.briefly.catalog.application;

import java.util.UUID;

import app.briefly.catalog.application.port.ProductStore;
import app.briefly.catalog.domain.BrandFact;
import app.briefly.catalog.domain.Product;
import app.briefly.shared.domain.UserId;
import app.briefly.shared.domain.error.BadRequestException;
import app.briefly.shared.domain.error.NotFoundException;

/** 제품 특징의 후보 찾기와 추가·수정·삭제를 맡는다. */
public final class ManageProductFacts {
	private final ProductStore products;
	private final FactFinder factFinder;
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

	public void updateFact(UserId user, UUID id, UUID factId, ManageProducts.FactInput input) {
		if (!products.updateFact(user, id, factId, input.content().strip(), blankToNull(input.evidence()))) {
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
