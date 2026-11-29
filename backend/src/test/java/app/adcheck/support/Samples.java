package app.adcheck.support;

import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.UUID;
import javax.imageio.ImageIO;

import app.adcheck.ad.domain.AdSubject;
import app.adcheck.ad.domain.Genre;
import app.adcheck.ad.domain.MixedLayout;
import app.adcheck.ad.domain.look.Look;
import app.adcheck.ad.domain.Brief;
import app.adcheck.ad.domain.CardCopy;
import app.adcheck.ad.domain.CardRole;
import app.adcheck.ad.domain.CopyResult;
import app.adcheck.ad.domain.Goal;
import app.adcheck.ad.domain.PhotoKind;
import app.adcheck.ad.domain.SlotCopy;
import app.adcheck.ad.domain.TemplateType;
import app.adcheck.ad.domain.context.AdBrand;
import app.adcheck.ad.domain.context.AdContext;
import app.adcheck.ad.domain.context.AdFact;
import app.adcheck.ad.domain.context.AdProduct;
import app.adcheck.catalog.application.CatalogForPages;
import app.adcheck.catalog.application.api.ProductSheet;

/** 테스트용 가상 브랜드와 정상 카피. */
public final class Samples {

	private Samples() {
	}

	public static final UUID BRAND_ID = UUID.fromString("00000000-0000-0000-0000-00000000b001");

	public static final UUID PRODUCT_ID = UUID.fromString("00000000-0000-0000-0000-00000000c001");

	public static AdBrand brand() {
		return new AdBrand(BRAND_ID, "온기로", "20대 후반 직장인 여성", new AdBrand.Tone(true, false, "친근함"),
				AdBrand.Category.GENERAL, List.of("스타벅스"), new AdBrand.Design("#E8A87C", null, null));
	}

	public static AdProduct product() {
		return new AdProduct(PRODUCT_ID, BRAND_ID, "온기로 데일리 텀블러 480ml", "29,000원", "https://example.com/shop");
	}

	public static List<AdFact> facts() {
		return List.of(
				new AdFact(UUID.randomUUID(), "fact_01", "보온 12시간", "자체 시험 결과 (2026, 95℃ → 12시간 후 62℃)"),
				new AdFact(UUID.randomUUID(), "fact_02", "무게 280g", "실측"),
				new AdFact(UUID.randomUUID(), "fact_03", "식기세척기 사용 가능", "제품 설명서"),
				new AdFact(UUID.randomUUID(), "fact_04", "가방 속에서 새지 않는 이중 잠금", null));
	}

	/** 글 모듈(page)이 읽는 같은 견본 재료 */
	public static ProductSheet sheet() {
		return CatalogForPages.sheet(ctx());
	}

	public static AdContext ctx() {
		return new AdContext(brand(), product(), facts(), List.of());
	}

	public static Brief brief(TemplateType t) {
		return Samples.createBrief(BRAND_ID, PRODUCT_ID, Goal.PURCHASE, t, "보온 12시간", "fact_01", List.of("fact_01"), null, null, List.of());
	}

	/** 테스트에서 생략한 브리프 항목은 도메인의 기본값을 쓴다. */
	public static Brief createBrief(UUID brandId, UUID productId, Goal goal, TemplateType template, String keyMessage, String keyFactId,
			List<String> evidence, String target, String tone, List<String> notes, Look look, Genre genre, Integer cardCount,
			AdSubject subject, MixedLayout mixedLayout, List<String> droppedFacts) {
		return new Brief(brandId, productId, goal, template, keyMessage, keyFactId, evidence, target, tone, notes, look, genre, cardCount,
				subject, mixedLayout, droppedFacts, null, null);
	}

	public static Brief createBrief(UUID brandId, UUID productId, Goal goal, TemplateType template, String keyMessage, String keyFactId,
			List<String> evidence, String target, String tone, List<String> notes, Look look, Genre genre, Integer cardCount,
			AdSubject subject, MixedLayout mixedLayout) {
		return createBrief(brandId, productId, goal, template, keyMessage, keyFactId, evidence, target, tone, notes, look, genre, cardCount, subject,
				mixedLayout, List.of());
	}

	public static Brief createBrief(UUID brandId, UUID productId, Goal goal, TemplateType template, String keyMessage, String keyFactId,
			List<String> evidence, String target, String tone, List<String> notes, Look look, Genre genre, Integer cardCount,
			AdSubject subject) {
		return createBrief(brandId, productId, goal, template, keyMessage, keyFactId, evidence, target, tone, notes, look, genre, cardCount, subject, null);
	}

	public static Brief createBrief(UUID brandId, UUID productId, Goal goal, TemplateType template, String keyMessage, String keyFactId,
			List<String> evidence, String target, String tone, List<String> notes, Look look, Genre genre, Integer cardCount) {
		return createBrief(brandId, productId, goal, template, keyMessage, keyFactId, evidence, target, tone, notes, look, genre, cardCount, null);
	}

	public static Brief createBrief(UUID brandId, UUID productId, Goal goal, TemplateType template, String keyMessage, String keyFactId,
			List<String> evidence, String target, String tone, List<String> notes) {
		return createBrief(brandId, productId, goal, template, keyMessage, keyFactId, evidence, target, tone, notes, Look.NONE, null, null);
	}

	private static SlotCopy s(String name, String text, String... facts) {
		return new SlotCopy(name, text, List.of(facts), false);
	}

	private static SlotCopy gk(String name, String text) {
		return new SlotCopy(name, text, List.of(), true);
	}

	public static CopyResult productIntro() {
		return new CopyResult(TemplateType.PRODUCT_INTRO, List.of(
				new CardCopy(1, CardRole.COVER, PhotoKind.PRODUCT, List.of(s("title", "아침 커피, 퇴근길에도 따뜻하게"), s("subtitle", "매일 손이 가는 텀블러"))),
				new CardCopy(2, CardRole.PROBLEM, null, List.of(s("title", "오후 3시, 커피가 식었나요?"), s("body", "출근길에 담아 온 커피가 점심만 지나도 미지근해져 아쉬웠나요?"))),
				new CardCopy(3, CardRole.PRODUCT, PhotoKind.PRODUCT, List.of(s("title", "온기로 데일리 텀블러"), s("body", "매일 들고 다니는 480ml 텀블러예요"))),
				new CardCopy(4, CardRole.BENEFIT, PhotoKind.DETAIL, List.of(s("title", "12시간 보온"), s("body", "95℃로 담은 물이 12시간 뒤에도 62℃. 자체 시험으로 확인했어요", "fact_01"))),
				new CardCopy(5, CardRole.BENEFIT, PhotoKind.SCENE, List.of(s("title", "가볍게 280g"), s("body", "하루 종일 가방에 넣고 다녀도 부담 없는 무게예요", "fact_02"))),
				new CardCopy(6, CardRole.BENEFIT, PhotoKind.DETAIL, List.of(s("title", "세척은 식기세척기로"), s("body", "뚜껑까지 식기세척기에 넣어도 괜찮아요", "fact_03"))),
				new CardCopy(7, CardRole.HOW_TO, PhotoKind.SCENE, List.of(s("title", "이렇게 쓰세요"), s("body", "뜨거운 물로 1분 예열한 뒤 음료를 담으면 더 오래 따뜻해요"))),
				new CardCopy(8, CardRole.CTA, null, List.of(s("title", "오늘부터 따뜻하게"), s("body", "프로필 링크에서 원하는 색을 골라 보세요")))),
				"아침에 담은 커피, 퇴근길에도 따뜻하게.\n\n온기로 데일리 텀블러는 12시간 보온(자체 시험)과 280g의 가벼운 무게로 매일 들고 다니기 좋아요.\n\n구매는 프로필 링크에서!",
				List.of("#텀블러", "#보온텀블러", "#데일리텀블러", "#직장인템"));
	}

	/** 룩북형: 사진 카드 다섯 장(표지·룩·소재·디테일·사이즈)에 한 줄 글, 마지막은 글만 있는 구매 안내 */
	public static CopyResult fashionLook() {
		return new CopyResult(TemplateType.FASHION_LOOK, List.of(
				new CardCopy(1, CardRole.COVER, PhotoKind.PRODUCT, List.of(s("title", "올겨울 첫 니트"), s("subtitle", "포근 청키 니트 컬렉션"))),
				new CardCopy(2, CardRole.PRODUCT, PhotoKind.SCENE, List.of(s("title", "툭 걸치는 오버핏"), s("body", "어깨선이 자연스럽게 떨어지는 핏"))),
				new CardCopy(3, CardRole.BENEFIT, PhotoKind.DETAIL, List.of(s("title", "울 70% 소재"), s("body", "도톰하지만 가볍게 입어요"))),
				new CardCopy(4, CardRole.BENEFIT, PhotoKind.DETAIL, List.of(s("title", "굵은 짜임"), s("body", "가까이 볼수록 드러나는 결"))),
				new CardCopy(5, CardRole.BENEFIT, PhotoKind.DETAIL, List.of(s("title", "세 가지 색"), s("body", "아이보리·카멜·오트밀, S·M·L"))),
				new CardCopy(6, CardRole.CTA, null, List.of(s("title", "내 옷장에 한 벌"), s("body", "프로필 링크에서 만나보세요")))),
				"올겨울 첫 니트, 포근 청키 니트 컬렉션.\n\n구매는 프로필 링크에서!",
				List.of("#니트", "#겨울니트"));
	}

	public static CopyResult info() {
		return new CopyResult(TemplateType.INFO, List.of(
				new CardCopy(1, CardRole.COVER, null, List.of(s("title", "커피가 빨리 식는 이유 4가지"), s("subtitle", "알고 나면 더 오래 따뜻하게 마실 수 있어요"))),
				new CardCopy(2, CardRole.KNOWLEDGE, null, List.of(s("title", "1. 열은 공기로 빠져요"), gk("body", "뚜껑을 열어 두면 김과 함께 열이 빠르게 날아가요. 마실 때만 열어 주세요"))),
				new CardCopy(3, CardRole.KNOWLEDGE, null, List.of(s("title", "2. 차가운 컵이 열을 뺏어요"), gk("body", "차가운 용기에 바로 담으면 용기를 데우는 데 열이 쓰여요. 미리 데워 두면 좋아요"))),
				new CardCopy(4, CardRole.KNOWLEDGE, null, List.of(s("title", "3. 양이 적을수록 빨리 식어요"), gk("body", "같은 컵이라도 음료가 적으면 더 빨리 식어요"))),
				new CardCopy(5, CardRole.KNOWLEDGE, null, List.of(s("title", "4. 바깥 온도도 중요해요"), gk("body", "추운 바깥에 오래 두면 식는 속도가 빨라져요"))),
				new CardCopy(6, CardRole.BRIDGE, PhotoKind.PRODUCT, List.of(s("title", "그래서 온기로는"), s("body", "이중 진공 구조로 12시간 보온. 자체 시험으로 확인했어요", "fact_01"))),
				new CardCopy(7, CardRole.CTA, null, List.of(s("title", "오늘부터 따뜻하게"), s("body", "프로필 링크에서 원하는 색을 골라 보세요")))),
				"커피가 빨리 식는 이유, 알고 계셨나요?\n\n구매는 프로필 링크에서!",
				List.of("#커피", "#텀블러"));
	}

	/** 가짜 앱 화면 캡처 (JPEG): 흰 바탕에 위쪽 막대, 글줄, 버튼. 글자가 많은 캡처처럼 보이게 */
	public static byte[] screenshot(int width, int height) {
		var img = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = img.createGraphics();
		g.setColor(Color.WHITE);
		g.fillRect(0, 0, width, height);
		g.setColor(new Color(0x3B5BDB));
		g.fillRect(0, 0, width, height / 12);
		g.setColor(new Color(0xCED4DA));
		int line = Math.max(16, height / 60);
		for (int y = height / 12 + line * 2; y < height * 0.8; y += line * 2) {
			g.fillRoundRect(width / 16, y, (int) (width * (0.5 + 0.35 * ((y / line) % 3) / 2.0)), line, line, line);
		}
		g.setColor(new Color(0x3B5BDB));
		g.fillRoundRect(width / 16, (int) (height * 0.86), width * 7 / 8, height / 14, 24, 24);
		g.dispose();
		try (var out = new ByteArrayOutputStream()) {
			ImageIO.write(img, "jpg", out);
			return out.toByteArray();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/** 그라데이션 가짜 사진 (JPEG). */
	public static byte[] photo(Color a, Color b) {
		var img = new BufferedImage(1200, 1200, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = img.createGraphics();
		g.setPaint(new GradientPaint(0, 0, a, 1200, 1200, b));
		g.fillRect(0, 0, 1200, 1200);
		g.setColor(new Color(255, 255, 255, 140));
		g.fillOval(380, 280, 440, 640);
		g.dispose();
		try (var out = new ByteArrayOutputStream()) {
			ImageIO.write(img, "jpg", out);
			return out.toByteArray();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
