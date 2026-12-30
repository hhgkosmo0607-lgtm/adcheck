package app.adcheck.catalog.application;

import java.util.List;
import java.util.UUID;

import app.adcheck.catalog.application.port.ProductStore;
import app.adcheck.catalog.domain.BrandFact;
import app.adcheck.catalog.domain.FactClashes;
import app.adcheck.catalog.domain.FactClashes.Clash;
import app.adcheck.shared.application.port.UnitOfWork;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.error.BadRequestException;
import app.adcheck.shared.domain.error.ConflictException;
import app.adcheck.shared.domain.error.NotFoundException;
import app.adcheck.shared.domain.number.KoreanNumbers;

/**
 * 확정 대기 사실을 확정하고, 값이 다른 사실을 새 값으로 바꾸거나 되돌린다.
 * 지금 값을 유지할 때는 새 사실을 지운다 (사실 삭제 API).
 */
public class ReviseFacts {

	private static final String SCOPE = "facts";

	private final ProductStore products;
	private final UnitOfWork work;

	public ReviseFacts(ProductStore products, UnitOfWork work) {
		this.products = products;
		this.work = work;
	}

	/** 새 값으로 바꾼 결과: 확정된 새 사실과 이전 값이 된 옛 사실 */
	public record Adopted(BrandFact adopted, BrandFact retired) {
	}

	/** 확정 대기 → 확정. 값이 다른 확정 사실이 있으면 FactClashException(409) */
	public BrandFact confirm(UserId user, UUID factId) {
		return confirm(user, factId, false);
	}

	/** 서로 다른 대상이라고 직접 선택한 경우에만 이번 확정에서 값 비교를 생략한다. */
	public BrandFact confirm(UserId user, UUID factId, boolean keepBoth) {
		return work.locked(user, SCOPE, () -> {
			var snapshot = factsOf(user, factId);
			var facts = snapshot.facts();
			BrandFact fact = pick(facts, factId);
			if (fact.confirmed()) return fact;
			if (fact.retired()) throw new ConflictException("이전 값은 되돌리기로 다시 확정할 수 있어요");
			if (!keepBoth) {
				List<Clash> found = snapshot.clashes().of(fact, facts);
				if (!found.isEmpty()) throw new FactClashException(found);
			}
			return save(user, fact.confirm());
		});
	}

	/** 제품의 확정 대기 사실 중 확정된 사실과 값이 다른 짝 */
	public List<Clash> clashes(UserId user, UUID productId) {
		var snapshot = productFacts(user, productId);
		return snapshot.clashes().among(snapshot.facts());
	}

	/** 새 값으로 바꾸기: 새 사실은 확정, 옛 사실은 이전 값 */
	public Adopted adopt(UserId user, UUID factId, UUID replacesId) {
		if (replacesId == null) throw new BadRequestException("바꿀 사실(replaces)을 골라주세요");
		return work.locked(user, SCOPE, () -> {
			var snapshot = factsOf(user, factId);
			var facts = snapshot.facts();
			BrandFact fresh = pick(facts, factId);
			// 다른 제품의 사실·남의 사실은 없는 것으로 본다
			BrandFact old = facts.stream().filter(f -> f.id().equals(replacesId)).findFirst().orElseThrow(() -> new NotFoundException("사실"));
			if (!fresh.pending()) throw new ConflictException("확정 대기 중인 사실만 새 값으로 바꿀 수 있어요");
			var found = snapshot.clashes().of(fresh, facts);
			if (found.stream().noneMatch(c -> c.current().id().equals(replacesId)))
				throw new BadRequestException("값이 다른 짝이 아니에요. 목록을 새로 고쳐 다시 골라주세요");
			if (found.size() > 1) throw new ConflictException("바꿀 값이 여러 개예요. 확정 목록에서 잘못된 사실을 먼저 고치거나 지워 주세요");
			BrandFact retired = save(user, old.retire(fresh.id()));
			return new Adopted(save(user, fresh.confirm()), retired);
		});
	}

	/** 되돌리기: 이전 값을 다시 확정으로, 대신했던 사실은 확정 대기로 */
	public BrandFact restore(UserId user, UUID factId) {
		return work.locked(user, SCOPE, () -> {
			var snapshot = factsOf(user, factId);
			var facts = snapshot.facts();
			BrandFact fact = pick(facts, factId);
			if (!fact.retired()) throw new ConflictException("이전 값만 되돌릴 수 있어요");
			// 되돌릴 때 대기로 옮기는 한 건 외에 다른 확정 값이 남으면 먼저 정리해야 한다.
			if (snapshot.clashes().of(fact, facts).stream().anyMatch(c -> !c.current().id().equals(fact.replacedBy()))) {
				throw new ConflictException("다른 확정 사실과 값이 달라요. 확정 목록에서 잘못된 사실을 먼저 고치거나 지워 주세요");
			}
			facts.stream().filter(f -> f.id().equals(fact.replacedBy()) && f.confirmed()).findFirst()
					.ifPresent(replacement -> save(user, replacement.backToPending()));
			return save(user, fact.confirm());
		});
	}

	private record ProductFacts(List<BrandFact> facts, FactClashes clashes) {
	}

	private ProductFacts factsOf(UserId user, UUID factId) {
		UUID productId = products.factProduct(user, factId).orElseThrow(() -> new NotFoundException("사실"));
		return productFacts(user, productId);
	}

	private ProductFacts productFacts(UserId user, UUID productId) {
		var product = products.find(user, productId).orElseThrow(() -> new NotFoundException("제품"));
		return new ProductFacts(products.facts(user, productId), new FactClashes(new KoreanNumbers(), product.name()));
	}

	private static BrandFact pick(List<BrandFact> facts, UUID factId) {
		return facts.stream().filter(f -> f.id().equals(factId)).findFirst().orElseThrow(() -> new NotFoundException("사실"));
	}

	private BrandFact save(UserId user, BrandFact fact) {
		products.saveFactState(user, fact);
		return fact;
	}
}
