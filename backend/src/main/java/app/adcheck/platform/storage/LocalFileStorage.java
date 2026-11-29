package app.adcheck.platform.storage;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;

/** 로컬 개발용 저장소. */
public class LocalFileStorage implements FileStorage {

	private final Path root;

	public LocalFileStorage(Path root) {
		this.root = root.toAbsolutePath().normalize();
	}

	@Override
	public void put(String path, byte[] bytes, String contentType) {
		try {
			Path target = resolve(path);
			Files.createDirectories(target.getParent());
			Files.write(target, bytes);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	@Override
	public byte[] get(String path) {
		try {
			return Files.readAllBytes(resolve(path));
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	@Override
	public void delete(String path) {
		try {
			Files.deleteIfExists(resolve(path));
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	@Override
	public void deleteAll(String prefix) {
		Path dir = resolve(prefix);
		if (dir.equals(root)) throw new IllegalArgumentException("저장소 전체는 지울 수 없습니다");
		if (!Files.exists(dir)) return;
		try (var paths = Files.walk(dir)) {
			for (Path p : paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private Path resolve(String path) {
		Path p = root.resolve(path).normalize();
		if (!p.startsWith(root)) throw new IllegalArgumentException("잘못된 경로");
		return p;
	}
}
