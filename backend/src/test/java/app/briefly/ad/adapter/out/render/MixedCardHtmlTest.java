package app.briefly.ad.adapter.out.render;

import static org.assertj.core.api.Assertions.*;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import app.briefly.ad.domain.*;
import app.briefly.ad.domain.render.*;
import app.briefly.support.Samples;

/** 혼합형 6역할의 긴 문안과 이스케이프·규격 검사를 확인한다. */
class MixedCardHtmlTest {
    @Test void focusedCoverCanMoveBandOrSeparateWithoutLosingCopy() {
        var card = longest().cards().getFirst();
        for (var placement : List.of(PhotoPlacement.FULL_TOP, PhotoPlacement.TOP)) {
            String html = CardHtml.build("", card, 1, 6, Samples.brand(), Samples.product(), Palette.forBrand(null),
                    "photo.jpg", null, "fixed", TemplateType.MIXED, null, placement, RenderInput.Options.DEFAULT, null);
            assertThat(html).contains("mixed-photo", "mixed-copy fit", card.text("title"), card.text("subtitle"));
            assertThat(html).contains(placement == PhotoPlacement.FULL_TOP ? "full-bleed band-top" : "with-photo split");
        }
    }
    @Test void coverBrandIsFlatAndHasAnExplicitPhotoPosition() throws Exception {
        String css = new org.springframework.core.io.ClassPathResource("render/card.css")
                .getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        String html = CardHtml.build(css, longest().cards().getFirst(), 1, 6, Samples.brand(), Samples.product(),
                Palette.forBrand(null), "photo.jpg", null, "fixed", TemplateType.MIXED, null,
                PhotoPlacement.TOP, RenderInput.Options.DEFAULT, null);
        assertThat(html).contains("class=\"mixed-brand on-photo\"", "text-shadow:none", "justify-content:center");
        String rule = css.substring(css.indexOf(".mixed.with-photo:not(.band-top)"));
        assertThat(rule.substring(0, rule.indexOf('}'))).contains("text-shadow:none").doesNotContain("rgba");
    }
    static CopyResult longest() {
        var roles = List.of(CardRole.COVER, CardRole.BENEFIT, CardRole.SCENE, CardRole.QUOTE, CardRole.TERMS, CardRole.CTA);
        var cards = java.util.stream.IntStream.range(0, roles.size()).mapToObj(i -> {
            var spec = MixedFlow.spec(roles.get(i));
            return new CardCopy(i + 1, spec.role(), spec.photoKind(), spec.slots().stream().map(s -> new SlotCopy(s.name(), "글".repeat(s.maxLength()), List.of("fact_01"), false)).toList());
        }).toList();
        return new CopyResult(TemplateType.MIXED, cards, "캡션", List.of());
    }
    /** 상세 카드는 제목과 입력 그대로의 표만 그린다. 남은 다른 칸(AI가 지어낸 표)은 그리지 않고 글자는 이스케이프한다 */
    @Test void specCardDrawsEnteredTableOnly() {
        var specs = new app.briefly.shared.domain.ProductSpecs(List.of(new app.briefly.shared.domain.ProductSpecs.SpecLine("용량", "350ml"),
                new app.briefly.shared.domain.ProductSpecs.SpecLine("<b>소재</b>", "도자기 & 유약")));
        var card = new CardCopy(3, CardRole.SPEC, PhotoKind.DETAIL, List.of(new SlotCopy("title", "꼼꼼히 살펴보세요", List.of(), false),
                new SlotCopy("body", "용량 999ml", List.of(), false)));
        var options = new RenderInput.Options(RenderInput.TextLayout.AUTO, true, java.util.Set.of(), null, null, specs);
        for (String photo : new String[]{"photo.jpg", null}) {
            String html = CardHtml.build("", card, 1, 4, Samples.brand(), Samples.product(), Palette.forBrand(null), photo, null, "fixed", TemplateType.MIXED, null, false, options, null);
            assertThat(html).contains("mixed-spec ", "꼼꼼히 살펴보세요", "350ml", "&lt;b&gt;소재&lt;/b&gt;", "도자기 &amp; 유약", photo == null ? "no-photo" : "mixed-photo")
                    .doesNotContain("999ml", "<b>");
            assertThat(html.split("mixed-spec-row", -1)).hasSize(3);
        }
    }
    @Test void sixRolesKeepTheirOwnLayoutAndPassLengthCheck() {
        var copy = longest(); LengthCheck.checkLengths(copy);
        for (var card : copy.cards()) {
            String html = CardHtml.build("", card, 1, 6, Samples.brand(), Samples.product(), Palette.forBrand(null), "photo.jpg", null, "fixed", TemplateType.MIXED, null, false, RenderInput.Options.DEFAULT, null);
            assertThat(html).contains("mixed-" + card.role().name().toLowerCase(), "mixed-photo", "mixed-copy fit", card.text("title"));
        }
    }
}
