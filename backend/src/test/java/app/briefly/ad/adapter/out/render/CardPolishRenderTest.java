package app.briefly.ad.adapter.out.render;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.Color;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import app.briefly.ad.domain.CardCopy;
import app.briefly.ad.domain.CardRole;
import app.briefly.ad.domain.CopyResult;
import app.briefly.ad.domain.PhotoKind;
import app.briefly.ad.domain.SlotCopy;
import app.briefly.ad.domain.TemplateType;
import app.briefly.ad.domain.render.RenderInput;
import app.briefly.shared.domain.PhotoFocus;
import app.briefly.support.Samples;

/** 공개 렌더링 입구만 써서 같은 시험 파일로 수정 전·후 비교 그림을 만든다 (-Prender). */
@Tag("render")
class CardPolishRenderTest {
	private static final Path OUT = Path.of("build/render-out");
	private static final Path PHOTOS = Path.of(System.getProperty("briefly.repoRoot", ".."), "web/public/examples/photos");

	@Test
	void mixedAndLookbookCardsRenderWithoutOverflow() throws Exception {
		Files.createDirectories(OUT);
		var rows = new ArrayList<List<BufferedImage>>();
		var renderer = new CardRenderer();
		try {
			for (boolean link : List.of(true, false)) {
				var mixed = mixed(link);
				var photos = new HashMap<Integer, RenderInput.Image>();
				// 밝은 바탕의 머그 실물 사진. 위 띠·가로 사진 한도·제품 자르기를 함께 비교한다.
				photos.put(1, photo("goods-3.jpg", new PhotoFocus(0.27, 0.48, 0.59, 0.39)));
				photos.put(2, photo("goods-3.jpg", new PhotoFocus(0.27, 0.48, 0.59, 0.39)));
				photos.put(3, photo("goods-1.jpg", new PhotoFocus(0.13, 0.33, 0.67, 0.43)));
				photos.put(4, photos.get(2));
				photos.put(5, photo("goods-2.jpg", null));
				rows.add(save(renderer.render(new RenderInput(mixed, Samples.brand(), Samples.product(), photos, null)),
						"polish-mixed-" + link));
				// 룩북 표지·장점은 짧은 부제/본문을 복잡한 옷 사진 위에, CTA는 그늘 위에 그린다.
				var look = Samples.fashionLook();
				var cards = look.cards().stream().map(c -> new CardCopy(c.index(), c.role(), c.photoKind(),
						c.slots().stream().map(s -> new SlotCopy(s.name(),
								s.name().equals("title") ? "매일 꺼내 입는 옷" : "단추까지 가볍게",
								s.factIds(), s.generalKnowledge())).toList())).toList();
				var last = cards.getLast();
				var changed = new ArrayList<>(cards);
				changed.set(changed.size() - 1, new CardCopy(last.index(), last.role(), last.photoKind(),
						List.of(slot("title", "마음에 드는 색을 골라요"), slot("body", ctaText(link)))));
				var shots = new HashMap<Integer, RenderInput.Image>();
				for (var c : cards) shots.put(c.index(), photo("fashion-2.jpg", null));
				rows.add(save(renderer.render(new RenderInput(new CopyResult(look.template(), changed, look.caption(), look.hashtags()),
						Samples.brand(), Samples.product(), shots, null)), "polish-lookbook-" + link));
			}
			ImageIO.write(sheet(rows), "jpg", OUT.resolve("polish-sheet.jpg").toFile());
		} finally {
			renderer.close();
		}
	}

	private static CopyResult mixed(boolean link) {
		return new CopyResult(TemplateType.MIXED, List.of(
				card(1, CardRole.COVER, "책상 위 작은 쉼표", "손에 맞는 머그"),
				card(2, CardRole.BENEFIT, "잡기 편한 손잡이", "넉넉한 손잡이로\n편하게 들어요"),
				card(3, CardRole.BENEFIT, "매일 쓰는 한 잔", "아침 커피부터\n저녁 차까지"),
				card(4, CardRole.BENEFIT, "오래 머무는 따뜻함", "손에 닿는 부드러운 곡선과 넉넉한 손잡이로 책상에서도 식탁에서도 편하게 한 잔을 즐겨 보세요."),
				card(5, CardRole.SCENE, "잠깐 쉬어 가는 자리", "좋아하는 차와 함께하는 오후"),
				card(6, CardRole.CTA, "내 책상에 어울리는 색", ctaText(link))), "캡션", List.of());
	}

	private static CardCopy card(int index, CardRole role, String title, String body) {
		return new CardCopy(index, role, PhotoKind.PRODUCT,
				List.of(slot("title", title), slot(role == CardRole.COVER ? "subtitle" : "body", body)));
	}

	private static SlotCopy slot(String name, String text) {
		return new SlotCopy(name, text, List.of(), false);
	}

	private static String ctaText(boolean link) {
		return link ? "프로필 링크에서 마음에 드는 색을 확인해 보세요." : "마음에 드는 색을 골라 보세요.";
	}

	private static RenderInput.Image photo(String file, PhotoFocus focus) throws Exception {
		return new RenderInput.Image(Files.readAllBytes(PHOTOS.resolve(file)), "image/jpeg", focus);
	}

	private static List<BufferedImage> save(List<byte[]> cards, String name) throws Exception {
		assertThat(cards).hasSize(6);
		var images = new ArrayList<BufferedImage>();
		for (int i = 0; i < cards.size(); i++) {
			var image = ImageIO.read(new ByteArrayInputStream(cards.get(i)));
			assertThat(image.getWidth()).isEqualTo(1080);
			assertThat(image.getHeight()).isEqualTo(1350);
			Files.write(OUT.resolve(name + "-" + (i + 1) + ".jpg"), cards.get(i));
			images.add(image);
		}
		return images;
	}

	private static BufferedImage sheet(List<List<BufferedImage>> rows) {
		var image = new BufferedImage(6 * 216, rows.size() * 270, BufferedImage.TYPE_INT_RGB);
		var g = image.createGraphics();
		g.setColor(Color.WHITE);
		g.fillRect(0, 0, image.getWidth(), image.getHeight());
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		for (int r = 0; r < rows.size(); r++)
			for (int c = 0; c < rows.get(r).size(); c++)
				g.drawImage(rows.get(r).get(c), c * 216, r * 270, 212, 266, null);
		g.dispose();
		return image;
	}
}
