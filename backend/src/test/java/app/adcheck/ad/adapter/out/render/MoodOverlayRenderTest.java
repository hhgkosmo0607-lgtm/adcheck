package app.adcheck.ad.adapter.out.render;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.Color;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Set;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.ScreenshotType;

import app.adcheck.ad.domain.CardCopy;
import app.adcheck.ad.domain.CardRole;
import app.adcheck.ad.domain.SlotCopy;
import app.adcheck.ad.domain.TemplateType;
import app.adcheck.ad.domain.look.CardStyle;
import app.adcheck.ad.domain.render.LayoutSpec;
import app.adcheck.ad.domain.render.Palette;
import app.adcheck.ad.domain.render.PhotoPlacement;
import app.adcheck.ad.domain.render.RenderInput;
import app.adcheck.ad.domain.render.Rgb;
import app.adcheck.support.Samples;

/** 글을 잠시 숨긴 배경 그림의 픽셀과 실제 글자색으로 대비를 잰다. 실제 AI·외부 사진을 쓰지 않는다. */
@Tag("render")
class MoodOverlayRenderTest {
    @Test
    void allMoodsKeepOverlayAndReadableCopy() throws Exception {
        String css = new ClassPathResource("render/card.css").getContentAsString(StandardCharsets.UTF_8);
        Path out = Path.of("build/render-out");
        Files.createDirectories(out);
        var card = new CardCopy(1, CardRole.COVER, null, List.of(
                new SlotCopy("title", "매일 가볍게", List.of(), false),
                new SlotCopy("subtitle", "빛나는 일상을 함께해요", List.of(), false),
                new SlotCopy("body", "가방 속에 가볍게 담아요", List.of(), false)));
        var chromium = new Chromium();
        try (var context = chromium.newContext()) {
            var files = new HashMap<String, RenderInput.Image>();
            context.route(CardHtml.ORIGIN + "/**", route -> chromium.serve(route, files));
            Page page = context.newPage();
            for (var mood : List.of(CardStyle.CASUAL, CardStyle.EMOTIONAL, CardStyle.PREMIUM, CardStyle.BOLD, CardStyle.CLEAN))
            for (String layout : List.of("split", "overlay", "lookbook", "lookbook-top"))
            for (var tone : List.of(Color.WHITE, Color.BLACK)) {
                boolean locked = !layout.equals("split");
                var template = layout.startsWith("lookbook") ? TemplateType.FASHION_LOOK : TemplateType.PRODUCT_INTRO;
                var placement = layout.equals("split") ? PhotoPlacement.TOP
                        : layout.equals("lookbook-top") ? PhotoPlacement.CAPTION_TOP
                        : layout.equals("lookbook") ? PhotoPlacement.CAPTION : PhotoPlacement.OVERLAY;
                var options = new RenderInput.Options(layout.equals("overlay") ? RenderInput.TextLayout.OVERLAY
                        : RenderInput.TextLayout.AUTO, true, Set.of(), null, null, null, mood);
                var palette = mood.palette(Palette.forBrand("#14243b"), "#14243b");
                files.put("/photo.jpg", new RenderInput.Image(Samples.photo(tone, tone), "image/jpeg"));
                String html = CardHtml.build(css, card, 1, 6, Samples.brand(), Samples.product(), palette,
                        CardHtml.ORIGIN + "/photo.jpg", null, "fixed", template, null, placement, options, "bubble");
                files.put("/mood.html", new RenderInput.Image(html.getBytes(StandardCharsets.UTF_8), "text/html"));
                page.navigate(CardHtml.ORIGIN + "/mood.html");
                page.evaluate(PageScripts.READY);
                page.evaluate(PageScripts.FIT);
                page.evaluate(PageScripts.COVER_BRAND, null);
                page.evaluate(PageScripts.FIT);
                page.evaluate(PageScripts.SOLID_CONTRAST);
                page.evaluate(PageScripts.CAPTION_CONTRAST);
                assertThat((List<?>) page.evaluate(PageScripts.OVERFLOW)).as("%s %s", mood, layout).isEmpty();
                if (locked) {
                    assertThat(page.locator(".panel").evaluate("e => getComputedStyle(e).backgroundColor")).isEqualTo("rgba(0, 0, 0, 0)");
                    assertThat(page.locator(".panel").evaluate("e => getComputedStyle(e).backgroundImage")).isEqualTo("none");
                    assertThat(page.locator(".panel").evaluate("e => getComputedStyle(e).borderRadius")).isEqualTo("0px");
                    assertThat(page.locator(".veil").evaluate("e => getComputedStyle(e).display")).isNotEqualTo("none");
                    assertThat(page.locator(".photo").evaluate("e => getComputedStyle(e).clipPath")).isEqualTo("none");
                }
                for (String selector : List.of(".body", ".subtitle")) {
                    assertThat(page.locator(selector).evaluate("e => getComputedStyle(e).fontFamily").toString()).contains("Pretendard").doesNotContain(mood == CardStyle.CASUAL ? "Jua" : "Gowun");
                    assertThat(((Number) page.locator(selector).evaluate("e => parseFloat(getComputedStyle(e).fontSize)")).doubleValue()).isGreaterThanOrEqualTo(LayoutSpec.BODY_MIN);
                    assertThat(Integer.parseInt(page.locator(selector).evaluate("e => getComputedStyle(e).fontWeight").toString())).isGreaterThanOrEqualTo(500);
                }
                checkContrast(page);
                page.screenshot(new Page.ScreenshotOptions().setType(ScreenshotType.JPEG).setPath(out.resolve(
                        "mood-overlay-" + mood.name().toLowerCase() + "-" + layout + "-" + (tone.equals(Color.WHITE) ? "bright" : "dark") + ".jpg")));
            }
        } finally {
            chromium.close();
        }
    }

    private static void checkContrast(Page page) throws Exception {
        var texts = page.locator(".panel > :is(.title,.body,.subtitle)");
        var colors = texts.evaluateAll("es => es.map(e => getComputedStyle(e).color.match(/[0-9.]+/g).slice(0,3).map(Number))");
        var boxes = texts.evaluateAll("es => es.map(e => { const r=e.getBoundingClientRect(); return [r.x,r.y,r.right,r.bottom]; })");
        texts.evaluateAll("es => es.forEach(e => e.style.visibility='hidden')");
        var background = ImageIO.read(new ByteArrayInputStream(page.screenshot()));
        texts.evaluateAll("es => es.forEach(e => e.style.removeProperty('visibility'))");
        for (int n = 0; n < texts.count(); n++) {
            var c = (List<?>) ((List<?>) colors).get(n);
            var fg = new Rgb(((Number)c.get(0)).intValue(), ((Number)c.get(1)).intValue(), ((Number)c.get(2)).intValue());
            var b = (List<?>) ((List<?>) boxes).get(n);
            double min = Double.POSITIVE_INFINITY;
            for (int y = (int)Math.ceil(((Number)b.get(1)).doubleValue()); y < ((Number)b.get(3)).doubleValue(); y += 4)
            for (int x = (int)Math.ceil(((Number)b.get(0)).doubleValue()); x < ((Number)b.get(2)).doubleValue(); x += 4) {
                Color pixel = new Color(background.getRGB(x, y));
                min = Math.min(min, fg.contrast(new Rgb(pixel.getRed(), pixel.getGreen(), pixel.getBlue())));
            }
            assertThat(min).as(texts.nth(n).getAttribute("class")).isGreaterThanOrEqualTo(n == 0 ? 3.0 : LayoutSpec.TEXT_CONTRAST);
            if (!fg.equals(new Rgb(255,255,255)))
                assertThat(texts.nth(n).evaluate("e => getComputedStyle(e).textShadow")).isEqualTo("none");
        }
    }
}
