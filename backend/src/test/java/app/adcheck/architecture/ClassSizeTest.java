package app.adcheck.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

/**
 * 메인 코드 파일 하나는 MAX_LINES줄을 넘지 않는다. 이미 큰 파일은 기준 목록의 줄 수보다 늘지 않게만 막는다
 * (줄이면 목록 숫자도 줄이고, MAX_LINES 아래로 내려가면 목록에서 지운다).
 */
class ClassSizeTest {
	static final int MAX_LINES = 300;
	static final String BASELINE = "/architecture/large-classes.txt";

	@Test
	void mainClassesStaySmall() throws IOException {
		var actual = sizes();
		var allowed = baseline();
		var problems = new TreeSet<String>();
		actual.forEach((file, lines) -> {
			int limit = allowed.getOrDefault(file, MAX_LINES);
			if (lines > limit) problems.add(file + " " + lines + "줄 (한도 " + limit + ")");
		});
		allowed.forEach((file, lines) -> {
			Integer now = actual.get(file);
			if (now == null || now <= MAX_LINES) problems.add(file + ": 기준 목록에서 지우기 (지금 " + now + "줄)");
			else if (now < lines) problems.add(file + ": 기준 목록 숫자를 " + now + "로 줄이기");
		});
		assertThat(problems).as("클래스 크기 (" + BASELINE + ")").isEmpty();
	}

	static Map<String, Integer> sizes() throws IOException {
		var root = Path.of("src/main/java");
		var out = new TreeMap<String, Integer>();
		try (var files = Files.walk(root)) {
			for (Path p : files.filter(f -> f.toString().endsWith(".java")).toList()) {
				out.put(root.relativize(p).toString().replace('\\', '/'), (int) Files.lines(p).count());
			}
		}
		return out;
	}

	private static Map<String, Integer> baseline() throws IOException {
		try (InputStream in = ClassSizeTest.class.getResourceAsStream(BASELINE)) {
			var out = new TreeMap<String, Integer>();
			if (in == null) return out;
			for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\n")) {
				String body = line.split("#", 2)[0].strip();
				if (body.isEmpty()) continue;
				String[] parts = body.split("\\s+");
				out.put(parts[0], Integer.parseInt(parts[1]));
			}
			return out;
		}
	}
}
