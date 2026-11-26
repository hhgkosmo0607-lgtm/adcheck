package app.briefly.catalog.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import app.briefly.catalog.domain.BrandFact.Source;
import app.briefly.shared.domain.number.KoreanNumbers;

/** 값이 다른 사실 찾기: 같은 대상·같은 단위·다른 값일 때만 짝이 된다. */
class FactClashesTest {

	private final FactClashes clashes = new FactClashes(new KoreanNumbers());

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
		BrandFact fresh = pending("가방 무게는 350g입니다.");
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
		assertThat(clashes.of(pending("뚜껑 무게 80g"), List.of(confirmed("본체 무게 280g")))).isEmpty();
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
}
