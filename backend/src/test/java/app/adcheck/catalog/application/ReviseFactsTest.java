package app.adcheck.catalog.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import app.adcheck.catalog.application.port.ProductStore;
import app.adcheck.catalog.domain.BrandFact;
import app.adcheck.catalog.domain.BrandFact.Source;
import app.adcheck.catalog.domain.Product;
import app.adcheck.shared.application.port.UnitOfWork;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.error.BadRequestException;
import app.adcheck.shared.domain.error.ConflictException;
import app.adcheck.shared.domain.error.NotFoundException;

/** 확정·새 값으로 바꾸기·되돌리기의 상태 변화 (가짜 저장소). */
class ReviseFactsTest {

	private final UserId user = new UserId(UUID.randomUUID());
	private final UUID productId = UUID.randomUUID();
	private final List<BrandFact> stored = new ArrayList<>();
	private final ProductStore products = mock(ProductStore.class);
	private final UnitOfWork work = new UnitOfWork() {
		@Override
		public <T> T locked(UserId u, String scope, Supplier<T> action) {
			return action.get();
		}
	};
	private final ReviseFacts revise = new ReviseFacts(products, work);

	private BrandFact old;
	private BrandFact fresh;
	private BrandFact plain;

	@BeforeEach
	void store() {
		old = add(new BrandFact(UUID.randomUUID(), "fact_01", "보온 12시간", "자체 시험"));
		fresh = add(BrandFact.pendingDraft("온기로 텀블러는 보온이 24시간 유지됩니다", null, Source.document("소개서.pdf", "1쪽", "보온 24시간"))
				.saved(UUID.randomUUID(), "fact_02"));
		plain = add(BrandFact.pendingDraft("색상은 세 가지다", null, Source.document("소개서.pdf", "2쪽", "색상은 세 가지")).saved(UUID.randomUUID(), "fact_03"));
		when(products.find(user, productId)).thenReturn(Optional.of(new Product(productId, UUID.randomUUID(), "온기로 텀블러", null, null)));
		when(products.facts(user, productId)).thenAnswer(inv -> List.copyOf(stored));
		when(products.factProduct(eq(user), any())).thenAnswer(inv -> stored.stream().anyMatch(f -> f.id().equals(inv.getArgument(1)))
				? Optional.of(productId) : Optional.empty());
		doAnswer(inv -> {
			BrandFact changed = inv.getArgument(1);
			stored.replaceAll(f -> f.id().equals(changed.id()) ? changed : f);
			return null;
		}).when(products).saveFactState(eq(user), any());
	}

	private BrandFact add(BrandFact fact) {
		stored.add(fact);
		return fact;
	}

	private BrandFact now(BrandFact fact) {
		return stored.stream().filter(f -> f.id().equals(fact.id())).findFirst().orElseThrow();
	}

	@Test
	void confirmsPendingFactWithoutClash() {
		assertThat(revise.confirm(user, plain.id()).confirmed()).isTrue();
		assertThat(now(plain).confirmed()).isTrue();
		// 이미 확정된 사실은 그대로 돌려준다
		assertThat(revise.confirm(user, old.id())).isEqualTo(old);
	}

	@Test
	void confirmWithDifferentValueIsRefusedWithTheClash() {
		assertThatThrownBy(() -> revise.confirm(user, fresh.id())).isInstanceOfSatisfying(FactClashException.class, e ->
				assertThat(e.clashes()).singleElement().satisfies(c -> {
					assertThat(c.current().id()).isEqualTo(old.id());
					assertThat(c.pendingValue()).isEqualTo("24시간");
					assertThat(c.currentValue()).isEqualTo("12시간");
				}));
		assertThat(now(fresh).pending()).isTrue();
		assertThat(revise.clashes(user, productId)).hasSize(1);
	}

	@Test
	void keepBothConfirmsOnlyOnExplicitRequestAndLeavesTheCurrentFactAlone() {
		assertThatThrownBy(() -> revise.confirm(user, fresh.id())).isInstanceOf(FactClashException.class);
		assertThat(now(fresh).pending()).isTrue();
		assertThat(revise.confirm(user, fresh.id(), true).confirmed()).isTrue();
		assertThat(now(fresh).confirmed()).isTrue();
		assertThat(now(old)).isEqualTo(old);
		assertThat(revise.clashes(user, productId)).isEmpty();
	}

	@Test
	void adoptConfirmsNewAndRetiresOldThenRestoreSwapsBack() {
		var adopted = revise.adopt(user, fresh.id(), old.id());
		assertThat(adopted.adopted().confirmed()).isTrue();
		assertThat(adopted.retired().retired()).isTrue();
		assertThat(adopted.retired().replacedBy()).isEqualTo(fresh.id());
		assertThat(now(fresh).confirmed()).isTrue();
		assertThat(now(old).retired()).isTrue();
		assertThat(revise.clashes(user, productId)).isEmpty();
		// 이전 값은 확정으로 바로 돌릴 수 없고 되돌리기를 써야 한다
		assertThatThrownBy(() -> revise.confirm(user, old.id())).isInstanceOf(ConflictException.class);
		assertThatThrownBy(() -> revise.confirm(user, old.id(), true)).isInstanceOf(ConflictException.class);

		BrandFact restored = revise.restore(user, old.id());
		assertThat(restored.confirmed()).isTrue();
		assertThat(restored.replacedBy()).isNull();
		assertThat(now(old).confirmed()).isTrue();
		// 대신했던 사실은 확정 대기로 돌아가 다시 고를 수 있다
		assertThat(now(fresh).pending()).isTrue();
		assertThat(revise.clashes(user, productId)).hasSize(1);
	}

	@Test
	void restoreWorksEvenWhenTheReplacementWasDeleted() {
		revise.adopt(user, fresh.id(), old.id());
		stored.removeIf(f -> f.id().equals(fresh.id()));
		assertThat(revise.restore(user, old.id()).confirmed()).isTrue();
	}

	@Test
	void wrongRequestsAreRefused() {
		// 값이 다른 짝이 아니다
		assertThatThrownBy(() -> revise.adopt(user, plain.id(), old.id())).isInstanceOf(BadRequestException.class);
		// 확정 대기가 아닌 사실로는 바꿀 수 없다
		assertThatThrownBy(() -> revise.adopt(user, old.id(), fresh.id())).isInstanceOf(ConflictException.class);
		// 이전 값이 아닌 사실은 되돌릴 수 없다
		assertThatThrownBy(() -> revise.restore(user, old.id())).isInstanceOf(ConflictException.class);
		// 없는 사실·남의 사실
		assertThatThrownBy(() -> revise.confirm(user, UUID.randomUUID())).isInstanceOf(NotFoundException.class);
		assertThatThrownBy(() -> revise.adopt(user, fresh.id(), UUID.randomUUID())).isInstanceOf(NotFoundException.class);
		assertThatThrownBy(() -> revise.adopt(user, fresh.id(), null)).isInstanceOf(BadRequestException.class);
		assertThatThrownBy(() -> revise.clashes(user, UUID.randomUUID())).isInstanceOf(NotFoundException.class);
	}

	@Test
	void conflictingBagWeightCannotBeConfirmedAndAdoptionRetiresOnlyTheChosenFact() {
		when(products.find(user, productId)).thenReturn(Optional.of(new Product(productId, UUID.randomUUID(), "데일리 크로스백", null, null)));
		var weight = add(new BrandFact(UUID.randomUUID(), "fact_04", "가방 무게는 350g입니다.", null));
		var next = add(BrandFact.pendingDraft("데일리 크로스백의 무게는 400g이다", null, Source.document("가격.xlsx", "1", "400g"))
				.saved(UUID.randomUUID(), "fact_05"));
		assertThatThrownBy(() -> revise.confirm(user, next.id())).isInstanceOf(FactClashException.class);
		assertThat(now(next).pending()).isTrue();
		var other = add(new BrandFact(UUID.randomUUID(), "fact_06", "중량 310g", null));
		assertThatThrownBy(() -> revise.adopt(user, next.id(), weight.id())).isInstanceOf(ConflictException.class);
		assertThat(now(weight).confirmed()).isTrue();
		assertThat(now(next).pending()).isTrue();
		stored.remove(other);
		revise.adopt(user, next.id(), weight.id());
		assertThat(now(weight).retired()).isTrue();
		assertThat(now(weight).replacedBy()).isEqualTo(next.id());
		assertThat(now(next).confirmed()).isTrue();
	}

	@Test
	void restoringDoesNotLeaveASecondConflictingValueConfirmed() {
		revise.adopt(user, fresh.id(), old.id());
		add(new BrandFact(UUID.randomUUID(), "fact_04", "보온 24시간", null));
		assertThatThrownBy(() -> revise.restore(user, old.id())).isInstanceOf(ConflictException.class);
		assertThat(now(old).retired()).isTrue();
		assertThat(now(fresh).confirmed()).isTrue();
	}
}
