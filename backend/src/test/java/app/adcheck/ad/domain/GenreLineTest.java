package app.adcheck.ad.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import app.adcheck.shared.domain.ProductLine;

/** 제품에 저장된 장르 이름 → 장르 → 업종 (상세페이지 구성 추천). 예전에 page·web이 글자로 비교하던 기준과 같다. */
class GenreLineTest {

	@Test
	void storedGenreDecidesTheProductLine() {
		assertThat(Genre.stored("FASHION").productLine()).isEqualTo(ProductLine.CLOTHING);
		assertThat(Genre.stored(" beauty ").productLine()).isEqualTo(ProductLine.COSMETICS);
		assertThat(Genre.stored(" food ").productLine()).isEqualTo(ProductLine.FOOD);
		assertThat(Genre.FOOD.available()).isTrue();
		assertThat(Genre.FOOD.label()).isEqualTo("식품");
		assertThat(Genre.FOOD.template()).isEqualTo(TemplateType.MIXED);
		assertThat(Genre.stored("GOODS").productLine()).isEqualTo(ProductLine.GENERAL);
		assertThat(Genre.stored("APP").productLine()).isEqualTo(ProductLine.GENERAL);
		assertThat(Genre.stored(null).productLine()).isEqualTo(ProductLine.GENERAL);
		assertThat(Genre.stored("모름").productLine()).isEqualTo(ProductLine.GENERAL);
	}

	@Test
	void unknownOrMissingNameIsTheDefaultGenre() {
		assertThat(Genre.stored(null)).isEqualTo(Genre.DEFAULT);
		assertThat(Genre.stored("NOPE")).isEqualTo(Genre.DEFAULT);
		assertThat(Genre.stored("FASHION")).isEqualTo(Genre.FASHION);
	}
}
