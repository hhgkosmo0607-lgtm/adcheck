package app.adcheck.ad.adapter.out.render;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.Color;
import java.awt.Font;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import app.adcheck.ad.domain.CardCopy;
import app.adcheck.ad.domain.CopyResult;
import app.adcheck.ad.domain.render.RenderInput;
import app.adcheck.shared.domain.PhotoFocus;
import app.adcheck.support.Samples;

/**
 * 나눈 글 칸이 글 양에 맞춰 줄고 사진 칸이 커지는지 눈으로 본다: 짧은 글·긴 글 × 가로·정사각·세로로 긴 사진·제품 위치 없는 가로 사진.
 * 가로 사진(머그)은 사진 칸이 커져도 확대되지 않아 양쪽 손잡이가 칸 끝에서 잘리지 않아야 하고, 좌우 분할 글 칸은 짧은 글이면 좁아져야 한다.
 * 글 배치는 '사진과 글 나누기'로 고정해 사진 카드가 모두 나눈 칸(위아래, 세로로 긴 사진은 좌우)으로 그려진다.
 * build/render-out/fit-panel-sheet.jpg 한 장에 행마다 [글 양·사진] 경우, 열은 사진 카드 (./gradlew test -Prender)
 */
@Tag("render")
class FitPanelRenderTest {
	static CardRenderer renderer;
	static final Path OUT = Path.of("build/render-out");
	/** 제품 소개형에서 사진이 들어가는 카드 (표지·제품·장점 둘·사용법) */
	static final List<Integer> PHOTO_CARDS = List.of(1, 3, 4, 5, 7);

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
	void panelHugsShortAndLongTextForWideSquareAndTallPhotos() throws Exception {
		Path photos = Path.of(System.getProperty("adcheck.repoRoot", ".."), "web/public/examples/photos");
		var shots = new LinkedHashMap<String, RenderInput.Image>();
		shots.put("가로", image(Files.readAllBytes(photos.resolve("goods-1.jpg")), new PhotoFocus(0.13, 0.33, 0.67, 0.43)));
		shots.put("정사각", image(square(Files.readAllBytes(photos.resolve("beauty-1.jpg")), 250), new PhotoFocus(0.22, 0.25, 0.57, 0.60)));
		shots.put("세로", image(Files.readAllBytes(photos.resolve("fashion-1.jpg")), new PhotoFocus(0.03, 0.08, 0.94, 0.9)));
		shots.put("세로·작은 제품", image(Files.readAllBytes(photos.resolve("goods-3.jpg")), new PhotoFocus(0.27, 0.48, 0.59, 0.39)));
		shots.put("가로·위치 없음", image(Files.readAllBytes(photos.resolve("goods-1.jpg")), null));
		var copies = Map.of("짧은 글", shortCopy(), "긴 글", longCopy());
		var options = new RenderInput.Options(RenderInput.TextLayout.SEPARATE, true, Set.of());
		var labels = new ArrayList<String>();
		var rows = new ArrayList<List<BufferedImage>>();
		for (var text : List.of("짧은 글", "긴 글")) {
			for (var shot : shots.entrySet()) {
				var cardPhotos = new HashMap<Integer, RenderInput.Image>();
				PHOTO_CARDS.forEach(i -> cardPhotos.put(i, shot.getValue()));
				var cards = renderer.render(new RenderInput(copies.get(text), Samples.brand(), Samples.product(), cardPhotos, null,
						0, false, options));
				assertThat(cards).hasSize(8);
				String name = "fit-panel-" + (text.equals("짧은 글") ? "short" : "long") + "-" + (labels.size() % shots.size() + 1);
				PhotoCropRenderTest.save(cards, name);
				labels.add(text + "·" + shot.getKey());
				rows.add(PHOTO_CARDS.stream().map(i -> PhotoCropRenderTest.image(cards.get(i - 1))).toList());
			}
		}
		ImageIO.write(sheet(labels, rows), "jpg", OUT.resolve("fit-panel-sheet.jpg").toFile());
	}

	/** 사진 카드 글을 아주 짧게 */
	static CopyResult shortCopy() {
		var copy = Samples.productIntro();
		var texts = Map.of(1, new String[] { "따뜻하게, 오래", "보온 텀블러" }, 3, new String[] { "온기로 텀블러", "480ml" },
				4, new String[] { "12시간 보온", "자체 시험" }, 5, new String[] { "가볍게 280g", "가방에 쏙" },
				7, new String[] { "1분 예열", "더 오래 따뜻해요" });
		return copy.withCards(copy.cards().stream().map(c -> {
			var t = texts.get(c.index());
			if (t == null) return c;
			return c.withSlotText("title", t[0]).withSlotText(c.text("subtitle") != null ? "subtitle" : "body", t[1]);
		}).toList());
	}

	/** 사진 카드 글을 글자 수 한도 가까이 길게 */
	static CopyResult longCopy() {
		var copy = Samples.productIntro();
		var texts = Map.of(1, new String[] { "아침 커피, 퇴근길에도 따뜻하게", "12시간 보온, 280g 가벼운 데일리 텀블러" },
				3, new String[] { "매일 들고 다니는 온기로 텀블러", "매일 들고 다니기 좋은 480ml, 손에 쏙 들어오는 크기에 뚜껑까지 한 번에 열리는 원터치 구조예요" },
				4, new String[] { "12시간 지나도 따뜻하게", "95℃로 담은 물이 12시간 뒤에도 62℃. 이중 진공 구조라 손에 닿는 바깥은 뜨겁지 않아요. 자체 시험으로 확인했어요" },
				5, new String[] { "가볍게 280g, 하루 종일", "하루 종일 가방에 넣고 다녀도 부담 없는 무게예요. 작은 가방에도 쏙 들어가 출근길에도 산책길에도 함께해요" },
				7, new String[] { "이렇게 쓰면 더 오래가요", "뜨거운 물로 1분 예열한 뒤 음료를 담으면 더 오래 따뜻해요. 쓰고 난 뒤에는 뚜껑을 열어 말리고 식기세척기에 넣어도 괜찮아요" });
		return copy.withCards(copy.cards().stream().map(c -> {
			var t = texts.get(c.index());
			if (t == null) return c;
			return c.withSlotText("title", t[0]).withSlotText(c.text("subtitle") != null ? "subtitle" : "body", t[1]);
		}).toList());
	}

	static RenderInput.Image image(byte[] bytes, PhotoFocus focus) {
		return new RenderInput.Image(bytes, "image/jpeg", focus);
	}

	/** 위에서 top px 아래부터 정사각으로 자른다 */
	static byte[] square(byte[] jpeg, int top) throws Exception {
		var img = PhotoCropRenderTest.image(jpeg);
		var sq = img.getSubimage(0, top, img.getWidth(), img.getWidth());
		var out = new ByteArrayOutputStream();
		ImageIO.write(sq, "jpg", out);
		return out.toByteArray();
	}

	/** 카드를 줄여 한 장에: 행마다 왼쪽에 이름표 */
	static BufferedImage sheet(List<String> labels, List<List<BufferedImage>> rows) {
		int w = 216, h = 270, label = 160;
		var out = new BufferedImage(label + PHOTO_CARDS.size() * w, rows.size() * h, BufferedImage.TYPE_INT_RGB);
		var g = out.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		g.setColor(Color.WHITE);
		g.fillRect(0, 0, out.getWidth(), out.getHeight());
		g.setColor(Color.BLACK);
		g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 18));
		for (int r = 0; r < rows.size(); r++) {
			g.drawString(labels.get(r), 8, r * h + h / 2);
			for (int c = 0; c < rows.get(r).size(); c++)
				g.drawImage(rows.get(r).get(c), label + c * w, r * h, w - 4, h - 4, null);
		}
		g.dispose();
		return out;
	}
}
