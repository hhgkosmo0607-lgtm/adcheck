package app.adcheck.ad.domain.context;

import static org.assertj.core.api.Assertions.*;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import app.adcheck.support.Samples;

/** 재료의 길이·중복·개수와 사본의 불변성을 확인한다. */
class AdMaterialTest {
    AdMaterial material(String text) { return new AdMaterial(text, AdMaterial.Source.PHOTO, null); }

    @Test void removesFactsDuplicatesAndInvalidText() {
        var candidates = new ArrayList<AdMaterial>();
        candidates.add(null);
        candidates.addAll(List.of(material("보온12시간"), material(" Soft Blue "), material("softblue"),
                material(" "), material("가".repeat(61)), material("나".repeat(60))));
        assertThat(Samples.ctx().withMaterials(candidates).materials()).containsExactly(
                material("Soft Blue"), material("나".repeat(60)));
    }

    @Test void keepsEightAndCopiesInput() {
        var candidates = new ArrayList<>(IntStream.range(0, 10).mapToObj(i -> material("재료 " + i)).toList());
        var ctx = Samples.ctx().withMaterials(candidates);
        candidates.clear();
        assertThat(ctx.materials()).hasSize(8);
        assertThatThrownBy(() -> ctx.materials().clear()).isInstanceOf(UnsupportedOperationException.class);
        assertThat(ctx.withProductTarget("새 대상").materials()).isEqualTo(ctx.materials());
        assertThat(Samples.ctx().materials()).isEmpty();
    }
}
