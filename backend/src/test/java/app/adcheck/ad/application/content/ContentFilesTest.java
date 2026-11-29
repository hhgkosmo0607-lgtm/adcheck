package app.adcheck.ad.application.content;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import app.adcheck.ad.application.port.ContentFiles;
import app.adcheck.shared.domain.UserId;

/** 저장 경로와 순서를 기존 파일과 같은 모양으로 유지한다. */
class ContentFilesTest {
	@Test
	void savesCardsWithExistingPathsAndJpegType() {
		var user = new UserId(UUID.fromString("00000000-0000-0000-0000-000000000001"));
		var content = UUID.fromString("00000000-0000-0000-0000-000000000002");
		var paths = new ArrayList<String>();
		var data = new ArrayList<byte[]>();
		ContentFiles files = (path, bytes, type) -> {
			paths.add(path);
			data.add(bytes);
			assertThat(type).isEqualTo("image/jpeg");
		};
		byte[] first = {1}, second = {2};
		assertThat(files.saveCards(user, content, List.of(first, second))).containsExactly(
				"00000000-0000-0000-0000-000000000001/contents/00000000-0000-0000-0000-000000000002/card-01.jpg",
				"00000000-0000-0000-0000-000000000001/contents/00000000-0000-0000-0000-000000000002/card-02.jpg");
		assertThat(data).containsExactly(first, second);
		assertThat(paths).hasSize(2);
		assertThat(files.saveCards(user, content, List.of())).isEmpty();
		assertThat(paths).hasSize(2);
	}
}
