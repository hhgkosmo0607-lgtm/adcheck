package app.briefly.page.adapter.out.render;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import app.briefly.page.adapter.out.render.DetailSlices.Slice;
import app.briefly.page.application.port.PagePainter;
import app.briefly.page.domain.BlockType;
import app.briefly.page.domain.PageDraft;
import app.briefly.page.domain.Section;
import app.briefly.page.domain.SectionKind;

/** 상세페이지 HTML과 자를 자리 (크로미움 없이). */
class DetailHtmlTest {

	@Test
	void buildsHeadAndOneSectionPerKindWithEscapedText() {
		UUID photo = UUID.randomUUID();
		var draft = new PageDraft("온기로 <텀블러>", List.of(
				new Section(SectionKind.HERO, null, photo, List.of(BlockType.TEXT.of("하루를 따뜻하게"))),
				new Section(SectionKind.FEATURE, "가벼워요", UUID.randomUUID(), List.of(BlockType.TEXT.of("<script>alert(1)</script>"))),
				new Section(SectionKind.SPECS, "상세 정보", null, List.of(BlockType.row("용량", "480ml"), BlockType.row("소재", "스테인리스"))),
				new Section(SectionKind.HOWTO, "사용법", null, List.of(BlockType.BULLET.of("헹궈요"), BlockType.BULLET.of("말려요"), BlockType.NOTICE.of("뜨거워요"))),
				new Section(SectionKind.PURCHASE, "구매 안내", null, List.of(BlockType.row("제품", "온기로")))));
		String html = DetailHtml.build("body{}", new PagePainter.Sheet(draft, "온기로", "#E8A87C",
				Map.of(photo, new PagePainter.Photo(new byte[0], "image/jpeg"))));
		assertThat(html).contains("<section class=\"head\"><img class=\"photo\" src=\"https://page.briefly.local/photo/" + photo,
				"<div class=\"brand\">온기로</div>", "<div class=\"title\">온기로 &lt;텀블러&gt;</div>", "--accent:#E8A87C",
				"<section class=\"feature tint\">", "POINT 01", "&lt;script&gt;alert(1)&lt;/script&gt;",
				"<table class=\"table\"><tr><th>용량</th><td>480ml</td></tr><tr><th>소재</th><td>스테인리스</td></tr></table>",
				"<ul class=\"bullets\"><li>헹궈요</li><li>말려요</li></ul><div class=\"notice\">뜨거워요</div>",
				"<section class=\"purchase\">");
		// 파일이 없는 사진은 그리지 않는다 (특징 구역의 사진)
		assertThat(html.split("<img", -1)).hasSize(2);
		assertThat(html).doesNotContain("<script>");
	}

	@Test
	void colorsFallBackToNeutralAndKeepTextReadable() {
		assertThat(DetailHtml.colors(null)).contains("--accent:#26262b", "--on-accent:#ffffff");
		assertThat(DetailHtml.colors("빨강")).contains("--accent:#26262b");
		// 밝은 대표색: 흰 바탕 위 강조 글자는 진한 색으로, 대표색 바탕 위 글자는 검정으로
		assertThat(DetailHtml.colors("#FFE066")).contains("--accent:#FFE066", "--accent-text:#26262b", "--on-accent:#16161a");
		assertThat(DetailHtml.colors("#1A3C8B")).contains("--accent-text:#1A3C8B", "--on-accent:#ffffff");
	}

	@Test
	void slicesCutOnlyAtSectionBoundaries() {
		assertThat(DetailSlices.cut(List.of(700, 1500, 2300, 3000, 3400), 1600))
				.containsExactly(new Slice(0, 1500), new Slice(1500, 3000), new Slice(3000, 3400));
		// 구역 하나가 한도보다 길면 그 구역만으로 한 장
		assertThat(DetailSlices.cut(List.of(400, 2400, 2600), 1600)).containsExactly(new Slice(0, 400), new Slice(400, 2400), new Slice(2400, 2600));
		assertThat(DetailSlices.cut(List.of(900), 1600)).containsExactly(new Slice(0, 900));
		assertThat(DetailSlices.cut(List.of(), 1600)).isEmpty();
	}
}
