package app.briefly.catalog.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.junit.jupiter.api.Test;

import app.briefly.catalog.domain.BrandFact.Source;
import app.briefly.catalog.domain.BrandFact.SourceKind;
import app.briefly.catalog.domain.BrandFact.Status;

/** 사실의 상태 바꾸기와 출처 기본값. */
class BrandFactTest {

	@Test
	void oldShapeIsConfirmedAndManual() {
		var fact = new BrandFact(UUID.randomUUID(), "fact_01", "보온 12시간", "자체 시험");
		assertThat(fact.status()).isEqualTo(Status.CONFIRMED);
		assertThat(fact.source()).isEqualTo(Source.MANUAL);
		assertThat(fact.replacedBy()).isNull();
		assertThat(fact.confirmed()).isTrue();
	}

	@Test
	void statusChangesKeepContentAndSource() {
		UUID newer = UUID.randomUUID();
		var pending = BrandFact.pendingDraft("보온 24시간", null, Source.document("소개서.pdf", "3쪽", "보온 24시간")).saved(UUID.randomUUID(), "fact_02");
		assertThat(pending.pending()).isTrue();

		var confirmed = pending.confirm();
		assertThat(confirmed.confirmed()).isTrue();
		assertThat(confirmed.source().kind()).isEqualTo(SourceKind.DOCUMENT);
		assertThat(confirmed.code()).isEqualTo("fact_02");

		var retired = confirmed.retire(newer);
		assertThat(retired.retired()).isTrue();
		assertThat(retired.replacedBy()).isEqualTo(newer);
		// 되돌리면 무엇이 대신했는지는 지운다
		assertThat(retired.confirm().replacedBy()).isNull();
		assertThat(confirmed.backToPending().pending()).isTrue();
	}

	@Test
	void sourceFillsPageAddressOnlyForPageCandidates() {
		assertThat(new Source(SourceKind.PAGE, " ", null, "소재 : 린넨 100%").withPageAddress("https://shop.example/1").name())
				.isEqualTo("https://shop.example/1");
		assertThat(new Source(SourceKind.PAGE, "https://other.example", null, null).withPageAddress("https://shop.example/1").name())
				.isEqualTo("https://other.example");
		assertThat(new Source(SourceKind.PHOTO, null, null, null).withPageAddress("https://shop.example/1").name()).isNull();
		assertThat(SourceKind.DOCUMENT.fromRequest()).isFalse();
		assertThat(SourceKind.PAGE.fromRequest()).isTrue();
	}
}
