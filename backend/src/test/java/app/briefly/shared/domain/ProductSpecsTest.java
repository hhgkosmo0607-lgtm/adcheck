package app.briefly.shared.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

import app.briefly.shared.domain.ProductSpecs.SpecLine;
import app.briefly.shared.domain.error.BadRequestException;
import tools.jackson.databind.json.JsonMapper;

/** 상세 정보의 줄 수·길이·빈 값 검사와 저장 모양. */
class ProductSpecsTest {
	@Test
	void keepsUpToSixLinesAtMaximumLengthAndStripsSpaces() {
		var lines = Collections.nCopies(ProductSpecs.MAX_LINES, new SpecLine(" " + "가".repeat(20) + " ", "나".repeat(40)));
		var specs = new ProductSpecs(lines);
		assertThat(specs.lines()).hasSize(6).allSatisfy(l -> assertThat(l.label()).hasSize(20));
		assertThat(ProductSpecs.orNone(null).hasLines()).isFalse();
		assertThat(new ProductSpecs(null)).isEqualTo(ProductSpecs.NONE);
	}

	@Test
	void rejectsTooManyLinesTooLongTextAndBlankParts() {
		var seven = Collections.nCopies(7, new SpecLine("용량", "350ml"));
		assertThatThrownBy(() -> new ProductSpecs(seven)).isInstanceOf(BadRequestException.class).hasMessageContaining("6줄");
		assertThatThrownBy(() -> new ProductSpecs(List.of(new SpecLine("가".repeat(21), "내용")))).hasMessageContaining("20자");
		assertThatThrownBy(() -> new ProductSpecs(List.of(new SpecLine("용량", "가".repeat(41))))).hasMessageContaining("40자");
		assertThatThrownBy(() -> new ProductSpecs(List.of(new SpecLine("용량", "  ")))).hasMessageContaining("모두");
		assertThatThrownBy(() -> new ProductSpecs(List.of(new SpecLine(null, "350ml")))).hasMessageContaining("모두");
		// 이모지처럼 두 글자 단위인 문자도 한 글자로 센다
		assertThat(new ProductSpecs(List.of(new SpecLine("용량", "😀".repeat(40)))).lines()).hasSize(1);
	}

	@Test
	void isImmutableAndRoundTripsAsJson() throws Exception {
		var source = new ArrayList<>(List.of(new SpecLine("무게", "320g")));
		var specs = new ProductSpecs(source);
		source.add(new SpecLine("소재", "도자기"));
		assertThat(specs.lines()).hasSize(1);
		var mapper = JsonMapper.builder().findAndAddModules().build();
		assertThat(mapper.readValue(mapper.writeValueAsString(specs), ProductSpecs.class)).isEqualTo(specs);
	}
}
