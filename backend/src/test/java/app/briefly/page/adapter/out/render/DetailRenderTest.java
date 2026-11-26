package app.briefly.page.adapter.out.render;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.Color;
import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import com.microsoft.playwright.Playwright;

import app.briefly.page.application.port.PagePainter;
import app.briefly.page.domain.Block;
import app.briefly.page.domain.BlockType;
import app.briefly.page.domain.PageDraft;
import app.briefly.page.domain.Section;
import app.briefly.page.domain.SectionKind;
import app.briefly.support.Samples;

/** 실제 크로미움으로 상세페이지를 그린다 (-Prender). 결과는 build/render-out/page-detail-*.jpg, 눈으로 본다. */
@Tag("render")
class DetailRenderTest {

	private static final Path OUT = Path.of("build/render-out");
	private static final Path PHOTOS = Path.of(System.getProperty("briefly.repoRoot", ".."), "web/public/examples/photos");

	@Test
	void detailPageRendersAsSlicesOf860Wide() throws Exception {
		Files.createDirectories(OUT);
		var photos = new HashMap<UUID, PagePainter.Photo>();
		UUID hero = photo(photos, "goods-1.jpg"), second = photo(photos, "goods-2.jpg"), third = photo(photos, "goods-3.jpg");
		var draft = new PageDraft("온기로 데일리 텀블러 480ml", List.of(
				new Section(SectionKind.HERO, null, hero, List.of(text("아침에 담은 온기를 퇴근길까지. 매일 들고 다니기 좋은 데일리 텀블러예요."))),
				new Section(SectionKind.FEATURE, "12시간 이어지는 온기", second, List.of(
						text("아침에 내린 커피가 오후 회의가 끝날 때까지 따뜻해요. 자체 시험에서 12시간 보온을 확인했어요."),
						text("얼음을 넣은 음료도 오래 시원하게 마실 수 있어요."))),
				new Section(SectionKind.FEATURE, "가방에 넣어도 가벼운 280g", third, List.of(
						text("노트북과 함께 넣어도 부담이 적은 무게예요."), BlockType.NOTICE.of("무게는 뚜껑을 포함해 실측한 값이에요."))),
				// 사진이 모자란 구역은 사진 없이, 띄어쓰기 없는 긴 글도 넘치지 않아야 한다
				new Section(SectionKind.FEATURE, "새지않는이중잠금으로가방속에서도안심하고들고다니는텀블러", null, List.of(
						text("뚜껑을돌려닫고잠금쇠를한번더내리면가방속에서흔들려도새지않아요그래서노트북과서류옆에두어도걱정이적어요".repeat(2)))),
				new Section(SectionKind.SPECS, "상세 정보", null, List.of(BlockType.row("용량", "480ml"), BlockType.row("무게", "280g"),
						BlockType.row("소재", "스테인리스 스틸(본체), 폴리프로필렌(뚜껑), 실리콘(패킹)"), BlockType.row("크기", "지름 7.5cm × 높이 21cm"),
						BlockType.row("관리법이름이아주긴항목", "식기세척기 사용 가능, 전자레인지 사용 불가"))),
				new Section(SectionKind.HOWTO, "이렇게 써 보세요", null, List.of(BlockType.BULLET.of("처음 쓰기 전에 따뜻한 물로 가볍게 헹궈요"),
						BlockType.BULLET.of("음료를 담고 뚜껑을 끝까지 돌려 닫아요"), BlockType.BULLET.of("잠금쇠를 내려 한 번 더 잠가요"))),
				new Section(SectionKind.PURCHASE, "구매 안내", null, List.of(BlockType.row("제품", "온기로 데일리 텀블러 480ml"),
						BlockType.row("가격", "29,000원"), BlockType.row("구매처", "https://example.com/shop/ongiro-daily-tumbler-480")))));

		var renderer = new DetailRenderer();
		List<byte[]> jpegs = renderer.paint(new PagePainter.Sheet(draft, "온기로", "#E8A87C", photos));

		assertThat(jpegs.size()).isGreaterThan(1);
		for (int i = 0; i < jpegs.size(); i++) {
			var image = ImageIO.read(new ByteArrayInputStream(jpegs.get(i)));
			assertThat(image.getWidth()).isEqualTo(DetailRenderer.WIDTH);
			assertThat(image.getHeight()).isGreaterThan(100);
			Files.write(OUT.resolve("page-detail-%02d.jpg".formatted(i + 1)), jpegs.get(i));
		}
		// 사진이 든 구역 하나가 한도를 넘지 않으면 모든 장이 한도 안쪽이다
		assertThat(jpegs).allSatisfy(j -> assertThat(ImageIO.read(new ByteArrayInputStream(j)).getHeight()).isLessThanOrEqualTo(2300));
		assertThat(overflowing(draft, photos)).isZero();

		// 대표색이 없고 사진도 없는 글: 중립색으로 그린다
		var plain = new PageDraft("포근 담요", List.of(new Section(SectionKind.FEATURE, "부드러운 감촉", null, List.of(text("매일 덮기 좋아요."))),
				new Section(SectionKind.PURCHASE, "구매 안내", null, List.of(BlockType.row("제품", "포근 담요")))));
		List<byte[]> plainJpegs = renderer.paint(new PagePainter.Sheet(plain, "포근", null, new HashMap<>()));
		assertThat(plainJpegs).hasSize(1);
		Files.write(OUT.resolve("page-detail-plain.jpg"), plainJpegs.getFirst());
		// 구매 안내는 줄무늬 차례(옅은 회색)와 상관없이 대표색(여기서는 중립색) 바탕이다
		var plainImage = ImageIO.read(new ByteArrayInputStream(plainJpegs.getFirst()));
		assertThat(new Color(plainImage.getRGB(10, plainImage.getHeight() - 10)).getRed()).isLessThan(80);
	}

	/** 같은 HTML을 열어 칸 밖으로 나간 글이 있는지 센다 */
	private static int overflowing(PageDraft draft, HashMap<UUID, PagePainter.Photo> photos) throws Exception {
		String css = Files.readString(Path.of("src/main/resources/render/page/detail.css")).replace("{{fontUrl}}", "about:blank");
		String html = DetailHtml.build(css, new PagePainter.Sheet(draft, "온기로", "#E8A87C", new HashMap<>()));
		try (var playwright = Playwright.create(); var browser = playwright.chromium().launch()) {
			var page = browser.newPage(new com.microsoft.playwright.Browser.NewPageOptions().setViewportSize(DetailRenderer.WIDTH, 1200));
			page.setContent(html);
			return ((Number) page.evaluate(DetailRenderer.OVERFLOW)).intValue();
		}
	}

	private static UUID photo(HashMap<UUID, PagePainter.Photo> photos, String name) throws Exception {
		UUID id = UUID.randomUUID();
		Path file = PHOTOS.resolve(name);
		byte[] bytes = Files.exists(file) ? Files.readAllBytes(file) : Samples.photo(Color.ORANGE, Color.DARK_GRAY);
		photos.put(id, new PagePainter.Photo(bytes, "image/jpeg"));
		return id;
	}

	private static Block text(String text) {
		return BlockType.TEXT.of(text);
	}
}
