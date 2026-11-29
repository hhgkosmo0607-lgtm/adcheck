package app.adcheck.ad.domain.look;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.Test;
import app.adcheck.ad.domain.Genre;
import app.adcheck.ad.domain.Goal;
import app.adcheck.ad.domain.render.Palette;
import app.adcheck.ad.domain.render.Rgb;
import tools.jackson.databind.json.JsonMapper;

class CardStyleTest {
    @Test void explicitChoiceWinsAndAutoUsesRequestBeforeTone() {
        assertThat(CardStyle.choose(CardStyle.CASUAL, Genre.BEAUTY, "차분함", "고급스럽게", Goal.EVENT)).isEqualTo(CardStyle.CASUAL);
        assertThat(CardStyle.choose(CardStyle.AUTO, Genre.APP, "친근함", "고급스럽게", Goal.PURCHASE)).isEqualTo(CardStyle.PREMIUM);
        assertThat(CardStyle.choose(null, Genre.BEAUTY, "발랄함", "강렬하게", Goal.PURCHASE)).isEqualTo(CardStyle.BOLD);
        assertThat(CardStyle.choose(null, Genre.APP, "발랄함", "", Goal.PURCHASE)).isEqualTo(CardStyle.CASUAL);
    }
    @Test void purposeAndGenreDefaultsAreDeterministic() {
        assertThat(CardStyle.choose(null, Genre.GOODS, null, null, Goal.EVENT)).isEqualTo(CardStyle.BOLD);
        assertThat(CardStyle.choose(null, Genre.FASHION, null, null, Goal.PURCHASE)).isEqualTo(CardStyle.EMOTIONAL);
        assertThat(CardStyle.choose(null, Genre.BEAUTY, null, null, Goal.PURCHASE)).isEqualTo(CardStyle.PREMIUM);
        assertThat(CardStyle.choose(null, Genre.APP, null, null, Goal.PURCHASE)).isEqualTo(CardStyle.CLEAN);
        assertThat(CardStyle.choose(null, null, null, null, null)).isEqualTo(CardStyle.CLEAN);
    }
    @Test void rememberedChoiceAndExplicitAutoStaySeparateAndOldJsonLoads() {
        Look premium = Look.NONE.withCardStyle(CardStyle.PREMIUM);
        assertThat(Look.NONE.orOptions(premium).cardStyle()).isEqualTo(CardStyle.PREMIUM);
        assertThat(Look.NONE.withCardStyle(CardStyle.AUTO).orOptions(premium).cardStyle()).isEqualTo(CardStyle.AUTO);
        var json = JsonMapper.builder().build();
        assertThat(json.readValue("{}", Look.class).cardStyle()).isNull();
        assertThat(json.readValue(json.writeValueAsString(premium), Look.class).cardStyle()).isEqualTo(CardStyle.PREMIUM);
        assertThat(Look.NONE.cardStyle()).isNull();
    }
    @Test void everyStyleHasTypographyAndAColorPolicy() {
        for (CardStyle style : CardStyle.values()) {
            assertThat(style.bodyFont()).isEqualTo("Pretendard");
            assertThat(style.palette(Palette.forBrand("#809060"), "#302030")).isNotNull();
            if (style != CardStyle.AUTO) assertThat(style.typography()).contains(style.titleFont());
        }
    }
    @Test void casualUsesLightBrandOrPhotoColorsWithReadableDarkText() {
        var photo = Palette.forBrand("#305080");
        assertThat(CardStyle.CASUAL.palette(photo, null)).isEqualTo(photo.light());
        assertThat(CardStyle.CASUAL.palette(photo, "#804030")).isEqualTo(Palette.forBrand("#804030").light());
        assertThat(CardStyle.CASUAL.palette(photo, null)).isNotEqualTo(CardStyle.CLEAN.palette(photo, null));
        for (String brand : new String[] { null, "#FFFFFF", "#000000", "#FFCC00", "#00FFFF", "invalid" }) {
            var palette = CardStyle.CASUAL.palette(photo, brand);
            assertThat(Rgb.parse(palette.background()).contrast(Rgb.parse(palette.foreground())))
                    .isGreaterThanOrEqualTo(Palette.MIN_CONTRAST);
        }
    }
    @Test void emotionalStaysWarmAndPremiumStaysNeutralWithReadableText() {
        for (var photo : new Palette[] { Palette.forBrand("#305080"), Palette.forBrand("#804030") }) {
            var warm = CardStyle.EMOTIONAL.palette(photo, "#0000FF");
            var calm = CardStyle.PREMIUM.palette(photo, "#0000FF");
            assertThat(warm).isEqualTo(new Palette("#F6EBDD", "#674C38")).isNotEqualTo(calm);
            assertThat(calm).isEqualTo(new Palette("#F2F1EE", "#56534D"));
            for (var palette : new Palette[] { warm, calm })
                assertThat(Rgb.parse(palette.background()).contrast(Rgb.parse(palette.foreground())))
                        .isGreaterThanOrEqualTo(Palette.MIN_CONTRAST);
        }
        assertThat(CardStyle.EMOTIONAL.placement()).isEqualTo(CardStyle.Placement.PHOTO);
    }
}
