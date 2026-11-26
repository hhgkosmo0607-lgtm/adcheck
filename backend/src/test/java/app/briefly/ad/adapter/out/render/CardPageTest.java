package app.briefly.ad.adapter.out.render;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import app.briefly.ad.domain.render.LayoutSpec;

/** 배치 규격(LayoutSpec)과 card.css가 같은 값을 쓰는지 크로미움 없이 확인한다. */
class CardPageTest {
	/** 렌더러가 배치 규격 말고 따로 넣는 변수 (색·분위기 글꼴·예시 사진 높이) 와 card.css 안에서 정하는 변수 */
	private static final Set<String> OTHER_VARIABLES = Set.of("bg", "fg", "light-bg", "light-fg", "title-font", "title-weight",
			"body-font", "body-weight", "creative-photo", "panel-min", "panel-max", "band-limit", "veil-limit", "caption-contrast");
	private static final Pattern NAME = Pattern.compile("--([a-z-]+)");

	@Test
	void layoutVariablesComeFromLayoutSpec() {
		assertThat(CardPage.LAYOUT_VARIABLES).contains("--card-w:1080px;", "--card-h:1350px;", "--gutter:76px;", "--band-h:513px;",
				"--band-pad:56px;", "--band-fade:88px;", "--panel-pad:60px;",
				"--quiet-band-h:410px;", "--side-box-w:420px;", "--top-panel-min:22%;", "--top-panel-max:45%;",
				"--side-panel-min:30%;", "--side-panel-max:50%;", "--cutout-panel-min:40%;", "--cutout-panel-max:50%;",
				"--quiet-panel-min:40%;", "--quiet-panel-max:40%;", "--mixed-panel-min:30%;", "--mixed-panel-max:46%;");
	}

	@Test
	void cardCssReadsLayoutNumbersOnlyFromVariables() throws IOException {
		String css = new ClassPathResource("render/card.css").getContentAsString(StandardCharsets.UTF_8);
		// 카드 크기·띠 높이를 숫자로 다시 쓰지 않는다
		assertThat(css).doesNotContain("1350px", "513px", "410px", "width: 1080px", "width:1080px");
		Set<String> layout = names(CardPage.LAYOUT_VARIABLES);
		Set<String> used = names(String.join(" ", Pattern.compile("var\\(--[a-z-]+").matcher(css).results()
				.map(m -> m.group().substring(4)).toList()));
		// card.css가 읽는 변수는 모두 렌더러가 넣고, 배치 규격 변수는 모두 card.css가 쓴다
		assertThat(used).allMatch(n -> layout.contains(n) || OTHER_VARIABLES.contains(n), "알려진 변수");
		assertThat(used).containsAll(layout);
	}

	@Test
	void besideBoxAndGutterMatchTheirShares() {
		// 옆 글 상자 쪽 몫은 여백 + 상자를 반올림한 값, 여백은 카드 너비의 7%
		assertThat((double) (LayoutSpec.GUTTER + LayoutSpec.BESIDE_BOX) / LayoutSpec.WIDTH).isCloseTo(LayoutSpec.BESIDE_SIDE, within(0.01));
		assertThat((double) LayoutSpec.GUTTER / LayoutSpec.WIDTH).isCloseTo(0.07, within(0.001));
		assertThat(LayoutSpec.TOP_PHOTO_GUESS).isEqualTo(810);
	}

	private static Set<String> names(String text) {
		var out = new TreeSet<String>();
		NAME.matcher(text).results().forEach(m -> out.add(m.group(1)));
		return out;
	}
}
