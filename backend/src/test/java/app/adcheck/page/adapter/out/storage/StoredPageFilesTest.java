package app.adcheck.page.adapter.out.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import app.adcheck.page.application.port.PageFiles;
import app.adcheck.platform.storage.LocalFileStorage;
import app.adcheck.shared.domain.UserId;

class StoredPageFilesTest {

	@Test
	void failedSecondWriteRemovesOnlyTheAttemptFolder(@TempDir Path root) throws IOException {
		var user = new UserId(UUID.randomUUID());
		var id = UUID.randomUUID();
		var storage = new LocalFileStorage(root) {
			@Override
			public void put(String path, byte[] bytes, String type) {
				super.put(path, bytes, type);
				if (path.endsWith("detail-02.jpg")) throw new IllegalStateException("두 번째 저장 실패");
			}
		};
		var files = new StoredPageFiles(storage);
		var old = files.write(user, id, List.of(new byte[] { 1 })).getFirst();
		assertThatThrownBy(() -> files.write(user, id, List.of(new byte[] { 2 }, new byte[] { 3 })))
				.isInstanceOf(IllegalStateException.class).hasMessage("두 번째 저장 실패");
		try (var folders = Files.list(root.resolve(PageFiles.folder(user, id)))) {
			assertThat(folders).containsExactly(root.resolve(old).getParent());
		}
		assertThat(storage.get(old)).containsExactly(1);
	}
}
