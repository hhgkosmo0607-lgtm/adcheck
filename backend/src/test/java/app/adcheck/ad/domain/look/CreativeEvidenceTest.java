package app.adcheck.ad.domain.look;

import app.adcheck.shared.domain.TextLayout;

import static org.assertj.core.api.Assertions.*;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class CreativeEvidenceTest {
	final UUID product = UUID.randomUUID();
	final LocalDate date = LocalDate.of(2026, 10, 19);
	@Test void reviewRequiresOriginalSourceAndApproval() {
		assertThatThrownBy(() -> new CreativeEvidence.Review(product, "가방에 넣기 편해요", "https://example.com/review", false)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new CreativeEvidence.Review(product, " ", "https://example.com/review", true)).isInstanceOf(IllegalArgumentException.class);
		for (String url : List.of("javascript:alert(1)", "file:///tmp/a", "https://user:password@example.com/a", "https:///broken"))
			assertThatThrownBy(() -> new CreativeEvidence.Review(product, "원문", url, true)).isInstanceOf(IllegalArgumentException.class);
		assertThat(new CreativeEvidence.Review(product, " 실제 원문 ", "https://example.com/review", true).quote()).isEqualTo("실제 원문");
	}
	@Test void offerRejectsInvalidPricePeriodAndMissingTerms() {
		assertThatThrownBy(() -> offer(100L, 101L, date, date, "조건 없음")).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> offer(100L, -1L, date, date, "조건 없음")).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> offer(100L, 10L, date, date.minusDays(1), "조건 없음")).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> offer(100L, 10L, date, date, " ")).isInstanceOf(IllegalArgumentException.class);
		assertThat(offer(100L, 0L, date, date, "회원 한정").requiredText()).contains("정상가 100원", "혜택가 0원", "회원 한정", "2026-10-19 ~ 2026-10-19 (한국 시간)");
	}
	@Test void comparisonRequiresMultipleItemsAndAttestation() {
		var items = List.of(new CreativeEvidence.Item(product, "p1_fact_01"), new CreativeEvidence.Item(UUID.randomUUID(), "p2_fact_01"));
		assertThatThrownBy(() -> new CreativeEvidence.Comparison("무게", "g", date, items, false)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new CreativeEvidence.Comparison("무게", "g", date, items.subList(0, 1), true)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new CreativeEvidence.Comparison("무게", " ", date, items, true)).isInstanceOf(IllegalArgumentException.class);
	}
	@Test void evidenceContainsExactlyOneMaterialAndKeepsJsonShape() {
		var review = new CreativeEvidence.Review(product, "실제 원문", "https://example.com/review", true);
		var offer = offer(100L, 10L, date, date, "조건 없음");
		var comparison = new CreativeEvidence.Comparison("무게", "g", date,
				List.of(new CreativeEvidence.Item(product, "p1_fact_01"), new CreativeEvidence.Item(UUID.randomUUID(), "p2_fact_01")), true);
		assertThatThrownBy(() -> new CreativeEvidence(null, null, null)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new CreativeEvidence(comparison, review, null)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new CreativeEvidence(comparison, null, offer)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new CreativeEvidence(null, review, offer)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new CreativeEvidence(comparison, review, offer)).isInstanceOf(IllegalArgumentException.class);
		var mapper = JsonMapper.builder().build();
		for (var evidence : List.of(new CreativeEvidence(comparison, null, null), new CreativeEvidence(null, review, null), new CreativeEvidence(null, null, offer))) {
			String json = mapper.writeValueAsString(evidence);
			assertThat(mapper.readTree(json).propertyNames()).containsExactlyInAnyOrder("comparison", "review", "offer");
			assertThat(mapper.readValue(json, CreativeEvidence.class)).isEqualTo(evidence);
			assertThat(evidence.material()).isIn(comparison, review, offer);
		}
		assertThat(comparison.requiredText()).containsExactly("무게", "g", "2026-10-19");
		assertThat(review.requiredText()).containsExactly(review.quote(), review.sourceUrl());
	}

	private CreativeEvidence.Offer offer(Long normal, Long sale, LocalDate start, LocalDate end, String terms) {
		return new CreativeEvidence.Offer(product, normal, sale, start, end, terms, "https://example.com/event", "https://example.com/buy", true);
	}
}
