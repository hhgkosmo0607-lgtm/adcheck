package app.briefly.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;

import app.briefly.ad.domain.CardRole;
import app.briefly.ad.domain.Genre;
import app.briefly.ad.domain.TemplateType;
import app.briefly.ad.domain.look.CreativeChoice.Direction;

/**
 * 모든 업무 enum(도메인 패키지의 enum)의 상수를 어느 클래스가 직접 고르는지 기준 목록과 비교한다.
 * 새 클래스가 종류 상수로 분기하기 시작하면 실패한다: enum 메서드·정책 객체로 모으거나, 그 자리가 맞으면 목록에 이유와 함께 더한다.
 * 목록에 있는데 더는 쓰지 않는 줄도 실패한다 (목록을 지금 코드에 맞게 줄인다).
 * 장르·방향·틀·카드 역할은 ObjectDesignTest가 더 엄격한 허용 목록으로 본다.
 */
class EnumSpreadTest {
	static final String BASELINE = "/architecture/enum-constant-access.txt";
	/** ObjectDesignTest가 허용 목록으로 따로 보는 enum */
	static final Set<String> STRICT = Set.of(Genre.class.getName(), Direction.class.getName(),
			TemplateType.class.getName(), CardRole.class.getName());

	@Test
	void enumConstantsDoNotSpreadToNewClasses() throws IOException {
		JavaClasses imported = new ClassFileImporter().withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
				.importPackages("app.briefly");
		var actual = accesses(imported);
		var allowed = baseline();
		var added = new TreeSet<>(actual);
		added.removeAll(allowed);
		var stale = new TreeSet<>(allowed);
		stale.removeAll(actual);
		assertThat(added).as("새로 종류 상수를 고르는 클래스 (enum 메서드·정책으로 모으거나 " + BASELINE + "에 더하기)").isEmpty();
		assertThat(stale).as("더는 쓰지 않는 기준 줄 (" + BASELINE + "에서 지우기)").isEmpty();
	}

	/** "업무 enum -> 상수를 고르는 클래스" 줄. enum 자신과 그 안쪽 클래스는 뺀다 */
	static Set<String> accesses(JavaClasses imported) {
		var out = new TreeSet<String>();
		for (JavaClass item : imported) {
			String origin = item.getName().split("\\$", 2)[0];
			for (var access : item.getFieldAccessesFromSelf()) {
				var owner = access.getTarget().getOwner();
				if (!owner.isEnum() || !owner.getPackageName().contains(".domain") || STRICT.contains(owner.getName())) continue;
				if (owner.getEnumConstants().stream().noneMatch(c -> c.name().equals(access.getTarget().getName()))) continue;
				String enumOrigin = owner.getName().split("\\$", 2)[0];
				if (origin.equals(enumOrigin)) continue;
				out.add(short_(owner.getName()) + " -> " + short_(origin));
			}
		}
		return out;
	}

	private static String short_(String name) {
		return name.replace("app.briefly.", "");
	}

	private static Set<String> baseline() throws IOException {
		try (InputStream in = EnumSpreadTest.class.getResourceAsStream(BASELINE)) {
			var out = new TreeSet<String>();
			if (in == null) return out;
			for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\n")) {
				String body = line.split("#", 2)[0].strip();
				if (!body.isEmpty()) out.add(body);
			}
			return out;
		}
	}
}
