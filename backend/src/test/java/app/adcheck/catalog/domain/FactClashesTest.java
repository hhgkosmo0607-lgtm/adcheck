package app.adcheck.catalog.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import app.adcheck.catalog.domain.BrandFact.Source;
import app.adcheck.shared.domain.number.KoreanNumbers;

/** 값이 다른 사실 찾기: 같은 대상·같은 단위·다른 값일 때만 짝이 된다. */
class FactClashesTest {

	private final FactClashes clashes = new FactClashes(new KoreanNumbers(), "데일리 크로스백");

	private static BrandFact confirmed(String content) {
		return new BrandFact(UUID.randomUUID(), "fact_c", content, null);
	}

	private static BrandFact pending(String content) {
		return BrandFact.pendingDraft(content, null, Source.document("소개서.pdf", "1쪽", content)).saved(UUID.randomUUID(), "fact_p");
	}

	@Test
	void sameSubjectSameUnitDifferentValueIsAClash() {
		BrandFact old = confirmed("보온 12시간");
		BrandFact fresh = pending("온기로 텀블러는 보온이 24시간 유지됩니다");
		assertThat(clashes.of(fresh, List.of(old, fresh))).singleElement().satisfies(c -> {
			assertThat(c.pending()).isEqualTo(fresh);
			assertThat(c.current()).isEqualTo(old);
			assertThat(c.unit()).isEqualTo("시간");
			assertThat(c.pendingValue()).isEqualTo("24시간");
			assertThat(c.currentValue()).isEqualTo("12시간");
		});
	}

	@Test
	void particleLeftAfterTheNumberDoesNotHideAClash() {
		// "320g으로"에서 숫자를 지우면 "으로"가 남는다. 이것 때문에 대상이 달라 보이면 안 된다
		BrandFact old = confirmed("무게 320g으로 가벼워요");
		BrandFact fresh = pending("크로스백 무게는 350g입니다.");
		assertThat(clashes.of(fresh, List.of(old, fresh))).singleElement().satisfies(c -> {
			assertThat(c.pendingValue()).isEqualTo("350g");
			assertThat(c.currentValue()).isEqualTo("320g");
		});
	}

	@Test
	void sameValueInAnotherNotationIsNotAClash() {
		// 1.2L과 1,200ml는 같은 값이다
		assertThat(clashes.of(pending("용량 1.2L"), List.of(confirmed("용량 1,200ml")))).isEmpty();
		assertThat(clashes.of(pending("정가 2만 9천 원"), List.of(confirmed("정가 29,000원")))).isEmpty();
	}

	@Test
	void differentUnitOrDifferentSubjectIsNotAClash() {
		// 단위가 다르다
		assertThat(clashes.of(pending("보온 24시간"), List.of(confirmed("보온 80%")))).isEmpty();
		// 대상이 다르다: 서로 빠진 낱말이 있다
		assertThat(clashes.of(pending("보온 24시간"), List.of(confirmed("보냉 12시간")))).isEmpty();
		// 숫자가 없는 사실은 비교하지 않는다
		assertThat(clashes.of(pending("새지 않는 이중 잠금"), List.of(confirmed("새지 않는 삼중 잠금")))).isEmpty();
	}

	@Test
	void onlyConfirmedFactsAreCompared() {
		BrandFact retired = confirmed("보온 12시간").retire(UUID.randomUUID());
		BrandFact waiting = pending("보온 10시간");
		assertThat(clashes.of(pending("보온 24시간"), List.of(retired, waiting))).isEmpty();
	}

	@Test
	void valueAlreadyHeldBySameSubjectIsNotAClash() {
		// 같은 대상의 다른 확정 사실이 이미 24시간을 말한다
		assertThat(clashes.of(pending("보온 24시간"), List.of(confirmed("보온 12시간"), confirmed("보온 최대 24시간")))).isEmpty();
	}

	@Test
	void amongListsEveryPendingClash() {
		BrandFact old = confirmed("무게 280g");
		BrandFact heavier = pending("무게 300g");
		BrandFact fine = pending("손잡이 길이 12cm");
		assertThat(clashes.among(List.of(old, heavier, fine))).extracting(FactClashes.Clash::pending).containsExactly(heavier);
	}

	@Test
	void subjectIgnoresNumbersFillersAndParticles() {
		assertThat(clashes.subject("온기로 텀블러는 보온이 최대 24시간 유지됩니다")).containsExactly("온기로", "텀블러는", "보온이");
		// 서술어가 달라도 같은 대상이다
		assertThat(FactClashes.sameSubject(clashes.subject("보온이 24시간 유지됩니다"), clashes.subject("보온이 12시간 지속돼요"))).isTrue();
		assertThat(FactClashes.sameSubject(clashes.subject("보온이 24시간 이어져요"), clashes.subject("보온 12시간"))).isTrue();
		assertThat(FactClashes.sameSubject(clashes.subject("29,000원"), clashes.subject("정가 29,000원"))).isFalse();
	}

	@Test
	void productNameAndItsWordReferToTheSameWeight() {
		var old = confirmed("크로스백 무게는 350g입니다.");
		var fresh = pending("데일리 크로스백의 무게는 400g이다");
		var copy = pending("이 제품의 무게는 0.4kg입니다.");
		var facts = List.of(old, fresh, copy);
		assertThat(clashes.of(fresh, facts)).containsExactly(new FactClashes.Clash(fresh, old, "g", "400g", "350g"));
		assertThat(new FactClashes(new KoreanNumbers()).of(fresh, facts)).isEmpty();
		var review = clashes.review(facts);
		assertThat(review.conflicts()).hasSize(2);
		assertThat(review.matchesPending()).containsExactly(fresh.id(), copy.id());
		assertThat(review.matchesConfirmed()).isEmpty();
	}

	@Test
	void aSingleProductNounOutsideTheNameStillRefersToThisProduct() {
		var old = confirmed("가방 무게는 350g입니다.");
		var fresh = pending("데일리 크로스백의 무게는 400g이다");
		assertThat(clashes.among(List.of(old, fresh))).containsExactly(new FactClashes.Clash(fresh, old, "g", "400g", "350g"));
		assertThat(clashes.review(List.of(old, fresh)).conflicts()).hasSize(1);
	}

	@Test
	void partsAndConditionsAreSeparateFromTheProductAndEachOther() {
		var weight = pending("무게 400g");
		assertThat(clashes.of(weight, List.of(confirmed("커버 무게 120g"), confirmed("커버의 무게 120g"),
				confirmed("총 무게 500g"), confirmed("1개 무게 20g"), confirmed("1팩 무게 200g")))).isEmpty();
		assertThat(clashes.of(pending("본체 무게 280g"), List.of(confirmed("뚜껑 무게 80g")))).isEmpty();
		assertThat(clashes.of(pending("내용량 350ml"), List.of(confirmed("용량 400ml")))).isEmpty();
		assertThat(clashes.of(pending("커버 무게 100g"), List.of(confirmed("커버의 무게 120g")))).hasSize(1);
		assertThat(clashes.of(pending("1팩 무게 150g"), List.of(confirmed("1팩 무게 200g"), confirmed("1개 무게 20g")))).hasSize(1);
	}

	@Test
	void measuredAttributesKeepTheirScopeAndUnit() {
		var named = new FactClashes(new KoreanNumbers(), "모닝 보틀 500ml");
		assertThat(named.of(pending("모닝 보틀 500ml의 중량은 400g이다"), List.of(confirmed("제품 무게 350g")))).hasSize(1);
		assertThat(clashes.of(pending("사이즈 10cm"), List.of(confirmed("크기 120 mm")))).hasSize(1);
		assertThat(clashes.of(pending("판매가는 3만 원"), List.of(confirmed("가격 29,000원")))).hasSize(1);
		assertThat(clashes.of(pending("용량 1L"), List.of(confirmed("용량은 800ml")))).hasSize(1);
		assertThat(clashes.of(pending("무게 350g"), List.of(confirmed("크기 25cm"), confirmed("용량 400g"),
				confirmed("뚜껑 무게 50g"), confirmed("무게 300~400g"), confirmed("무게 320g, 높이 20cm")))).isEmpty();
		assertThat(clashes.of(pending("가로 20cm"), List.of(confirmed("세로 30cm"), confirmed("폭 12cm")))).isEmpty();
		assertThat(clashes.of(pending("정가 3만원"), List.of(confirmed("할인가 2만원"), confirmed("배송비 3000원")))).isEmpty();
		assertThat(clashes.of(pending("소형 크로스백 무게 300g"), List.of(confirmed("대형 크로스백 무게 400g")))).isEmpty();
		assertThat(clashes.of(pending("가방 30cm"), List.of(confirmed("가방 50cm")))).isEmpty();
		assertThat(clashes.of(pending("13인치 노트북 수납 가능"), List.of(confirmed("15인치 노트북 수납 가능")))).isEmpty();
	}

	@Test
	void duplicatesIgnoreSpacingUnitsAndSimpleEndingsButKeepDifferentClaims() {
		same("크로스백 무게는 350g입니다.", "무게 350 g");
		same("용량 1.2L", "용량 1,200ml");
		same("판매가 29,000원", "판매가는 2만 9천 원입니다.");
		same("13인치 노트북 수납 가능", "13 인치 노트북 수납이 가능합니다.");
		same("13인치 노트북을 수납할 수 있다", "13인치 노트북 수납할 수 있습니다.");
		same("구성품 5개", "상품의 구성품은 5개입니다.");
		same("예약 주문이 된다", "이 상품은 예약 주문이 됩니다.");
		same("충전 단자가 있다", "제품에는 충전 단자가 있어요.");
	}

	@Test
	void servingSizeAndVolumeWorkAcrossProducts() {
		var food = new FactClashes(new KoreanNumbers(), "아침 오트밀");
		same(food, "1회 제공량 30g", "1회 제공량은 30g이다");
		same(food, "아침 오트밀의 1회 제공량 30g", "오트밀 1 회 제공량은 0.03kg이에요.");
		var old = confirmed("용량은 500ml");
		var fresh = pending("용량 350ml");
		assertThat(food.of(fresh, List.of(old))).containsExactly(new FactClashes.Clash(fresh, old, "ml", "350ml", "500ml"));

		var cosmetic = new FactClashes(new KoreanNumbers(), "수분 세럼");
		same(cosmetic, "용량 50ml", "50mL");
		same(cosmetic, "세럼의 용량은 50ml예요.", "수분 세럼: 50 mL");
	}

	@Test
	void duplicatesKeepScopeQualifiersAndNumberPositions() {
		var review = clashes.review(List.of(confirmed("소재는 나일론 100%"), pending("겉감은 나일론 100%이다."),
				pending("안감은 나일론 100%"), confirmed("13인치 노트북"), pending("13인치 노트북 수납 가능"),
				pending("13인치 태블릿"), confirmed("생활 방수"), pending("생활 방수 불가"),
				confirmed("무게 350g"), pending("가방 무게 350g"), pending("중량 350g"), pending("무게 약 350g"),
				confirmed("할인가 3000원"), pending("할인 3000원"),
				confirmed("1회 제공량 30g"), pending("2회 제공량 30g"), pending("1회 제공량 30ml"),
				confirmed("본체 50g, 뚜껑 10g"), pending("본체 10g, 뚜껑 50g"),
				confirmed("용량 50ml"), pending("리필 용량 50ml"), pending("1회 50ml"),
				confirmed("포켓 5개").retire(UUID.randomUUID()), pending("포켓 5개"), pending("내부 포켓 5개")));
		assertThat(review.matchesConfirmed()).isEmpty();
		assertThat(review.matchesPending()).isEmpty();
	}

	private void same(String first, String second) {
		same(clashes, first, second);
	}

	private static void same(FactClashes product, String first, String second) {
		var fresh = pending(second);
		var review = product.review(List.of(confirmed(first), fresh));
		assertThat(review.conflicts()).as(second).isEmpty();
		assertThat(review.matchesConfirmed()).as(second).containsExactly(fresh.id());
	}

	@Test
	void existingConflictIsReportedOnceEvenWhenPendingRepeatsOneSide() {
		var first = confirmed("가방 무게는 350g입니다.");
		var second = confirmed("데일리 크로스백의 무게는 400g이다");
		var fresh = pending("무게 400 g");
		var review = clashes.review(List.of(first, second, fresh, confirmed("무게 310g").retire(first.id())));
		assertThat(review.conflicts()).hasSize(2);
		assertThat(review.conflicts()).filteredOn(c -> c.factId().equals(fresh.id())).singleElement()
				.satisfies(c -> assertThat(c.currentId()).isEqualTo(first.id()));
		assertThat(review.matchesConfirmed()).containsExactly(fresh.id());
	}
}
