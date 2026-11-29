package app.adcheck.ad.adapter.out.ai;

import static org.assertj.core.api.Assertions.assertThat;
import java.util.Set;
import org.junit.jupiter.api.Test;
import app.adcheck.ad.domain.look.CreativeChoice;

class CreativeChoiceTextTest {
	@Test void layoutInstructionsKeepAllocationAndConditions() {
		for (var layout : CreativeChoice.Layout.values()) {
			var choice = new CreativeChoice("choice-v1", CreativeChoice.Direction.FEATURE,
					Set.of(CreativeChoice.Preference.BIG_PHOTO, CreativeChoice.Preference.SHORT_COPY), layout);
			assertThat(CreativeChoiceText.instructions(choice)).contains("조건",
					layout == CreativeChoice.Layout.PHOTO_FIRST ? "글 아래쪽" : "글 위쪽",
					layout == CreativeChoice.Layout.PHOTO_FIRST ? "70%" : "45%");
		}
	}
}
