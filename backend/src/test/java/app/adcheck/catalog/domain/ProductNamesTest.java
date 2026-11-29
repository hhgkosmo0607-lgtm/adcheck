package app.adcheck.catalog.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class ProductNamesTest {

	private static Product product(String name) {
		return new Product(UUID.randomUUID(), UUID.randomUUID(), name, null, null);
	}

	private final Product crossbag = product("데일리 크로스백");
	private final Product tumbler = product("온기로 텀블러 480ml");
	private final Product tumblerBig = product("온기로 텀블러 600ml");

	@Test
	void sameNameIgnoringSpacesCaseAndSymbolsMatches() {
		var all = List.of(crossbag, tumbler, tumblerBig);
		assertThat(ProductNames.match("데일리크로스백", all)).contains(crossbag);
		assertThat(ProductNames.match("온기로 텀블러 480ML", all)).contains(tumbler);
		assertThat(ProductNames.match("[온기로] 텀블러 (480ml)", all)).contains(tumbler);
	}

	@Test
	void containedNameMatchesOnlyWhenOneProductOverlaps() {
		var all = List.of(crossbag, tumbler, tumblerBig);
		// 브랜드명을 붙여 쓴 이름도 겹치는 제품이 하나면 그 제품이다
		assertThat(ProductNames.match("모닝데이 데일리 크로스백", all)).contains(crossbag);
		// "온기로 텀블러"는 두 제품에 다 들어 있어 고르지 않는다 (새 제품도 아니고 엉뚱한 제품도 아니게)
		assertThat(ProductNames.match("온기로 텀블러", all)).isEmpty();
		// 너무 짧은 이름은 겹침으로 맞추지 않는다
		assertThat(ProductNames.match("백", all)).isEmpty();
		assertThat(ProductNames.match("새 보틀 500ml", all)).isEmpty();
		assertThat(ProductNames.match("", all)).isEmpty();
		assertThat(ProductNames.match(null, all)).isEmpty();
	}

	@Test
	void sameNameTwiceTakesTheFirstInListOrder() {
		Product recent = product("데일리 크로스백");
		Product older = product("데일리 크로스백");
		// 저장소 목록은 최근에 고친 제품이 앞이다
		assertThat(ProductNames.match("데일리 크로스백", List.of(recent, older))).contains(recent);
	}

	@Test
	void cleanNameTrimsSpacesAndLength() {
		assertThat(ProductNames.clean("  새   보틀\n500ml ")).contains("새 보틀 500ml");
		assertThat(ProductNames.clean(" - ")).isEmpty();
		assertThat(ProductNames.clean(null)).isEmpty();
		assertThat(ProductNames.clean("가".repeat(100)).orElseThrow()).hasSize(ProductNames.MAX_NAME);
	}
}
