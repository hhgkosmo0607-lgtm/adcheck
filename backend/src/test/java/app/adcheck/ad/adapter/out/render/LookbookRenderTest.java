package app.adcheck.ad.adapter.out.render;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.Color;
import java.awt.Font;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import app.adcheck.ad.domain.render.RenderInput;
import app.adcheck.shared.domain.PhotoFocus;
import app.adcheck.support.Samples;

/**
 * 룩북형 카드를 실제 패션 사진(web/public/examples/photos/fashion-*.jpg)으로 그려 눈으로 본다:
 * 사진 카드에 색 띠·글 상자·나눈 글 칸·흐린 띠가 없고 사진이 카드를 꽉 채우는지.
 * build/render-out/lookbook-sheet.jpg 한 장에 위부터 [제품 위치 있음, 위치 없음, 제품이 아래쪽(합성)].
 * (./gradlew test -Prender)
 */
@Tag("render")
class LookbookRenderTest {
	static CardRenderer renderer;
	static final Path OUT = Path.of("build/render-out");

	@BeforeAll
	static void start() throws Exception {
		renderer = new CardRenderer();
		Files.createDirectories(OUT);
	}

	@AfterAll
	static void stop() {
		renderer.close();
	}

	@Test
	void photoCardsHaveNoColoredBoxes() throws Exception {
		Path dir = Path.of(System.getProperty("adcheck.repoRoot", ".."), "web/public/examples/photos");
		// 제품 위치는 사진을 보고 잡은 값: 펼친 니트, 위까지 쌓은 니트, 가운데 위쪽에 쌓은 니트
		var real = List.of(
				new PhotoCropRenderTest.Shot(Files.readAllBytes(dir.resolve("fashion-1.jpg")), new PhotoFocus(0.03, 0.15, 0.97, 0.85)),
				new PhotoCropRenderTest.Shot(Files.readAllBytes(dir.resolve("fashion-2.jpg")), new PhotoFocus(0, 0, 1, 0.95)),
				new PhotoCropRenderTest.Shot(Files.readAllBytes(dir.resolve("fashion-3.jpg")), new PhotoFocus(0, 0.12, 1, 0.64)));
		var bottom = PhotoCropRenderTest.synthetic(1200, 1600, new PhotoFocus(0.3, 0.6, 0.4, 0.32));
		var rows = new LinkedHashMap<String, List<BufferedImage>>();
		rows.put("위치O", draw(real, true, "lookbook-focus"));
		rows.put("위치X", draw(real, false, "lookbook-blind"));
		rows.put("제품 아래", draw(List.of(bottom), true, "lookbook-bottom"));
		ImageIO.write(sheet(rows), "jpg", OUT.resolve("lookbook-sheet.jpg").toFile());
	}

	/** 사진 카드(1~5번)에 사진을 돌려 가며 넣어 그린다 */
	private static List<BufferedImage> draw(List<PhotoCropRenderTest.Shot> shots, boolean known, String name) throws Exception {
		var photos = new HashMap<Integer, RenderInput.Image>();
		for (int i = 1; i <= 5; i++) {
			var shot = shots.get((i - 1) % shots.size());
			photos.put(i, new RenderInput.Image(shot.bytes(), "image/jpeg", known ? shot.focus() : null));
		}
		var cards = renderer.render(new RenderInput(Samples.fashionLook(), Samples.brand(), Samples.product(), photos, null));
		assertThat(cards).hasSize(6);
		PhotoCropRenderTest.save(cards, name);
		return new ArrayList<>(cards.stream().map(PhotoCropRenderTest::image).toList());
	}

	private static BufferedImage sheet(Map<String, List<BufferedImage>> rows) {
		int w = 216, h = 270, label = 110;
		var out = new BufferedImage(label + 6 * w, 40 + rows.size() * h, BufferedImage.TYPE_INT_RGB);
		var g = out.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		g.setColor(Color.WHITE);
		g.fillRect(0, 0, out.getWidth(), out.getHeight());
		g.setColor(Color.BLACK);
		g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 22));
		g.drawString("lookbook", 10, 28);
		g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 18));
		int r = 0;
		for (var row : rows.entrySet()) {
			g.drawString(row.getKey(), 8, 40 + r * h + h / 2);
			for (int c = 0; c < row.getValue().size(); c++)
				g.drawImage(row.getValue().get(c), label + c * w, 40 + r * h, w - 4, h - 4, null);
			r++;
		}
		g.dispose();
		return out;
	}
}
