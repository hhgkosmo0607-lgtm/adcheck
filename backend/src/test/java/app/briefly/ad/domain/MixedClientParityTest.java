package app.briefly.ad.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** 웹의 사진 카드 기준이 서버와 같은지 확인한다. 이 저장소에는 앱(mobile) 폴더가 없어 앱 대조는 뺐다. */
class MixedClientParityTest {
	private static final Path ROOT = Path.of(System.getProperty("briefly.repoRoot", ".."));

	@ParameterizedTest
	@CsvSource({
			"web/src/domain/ad-create/mixed-flow.ts, MIXED_PHOTO_CARD_MIN_PHOTOS"
	})
	void photoCardThresholdMatchesServer(String file, String constant) throws Exception {
		String source = Files.readString(ROOT.resolve(file));
		var declaration = Pattern.compile("\\bconst\\s+" + constant + "\\s*=\\s*(\\d+)\\s*;").matcher(source);
		assertThat(declaration.find()).as("%s의 %s 상수", file, constant).isTrue();
		assertThat(Integer.parseInt(declaration.group(1))).as(file).isEqualTo(MixedFlow.PHOTO_CARD_MIN_PHOTOS);
	}
}
