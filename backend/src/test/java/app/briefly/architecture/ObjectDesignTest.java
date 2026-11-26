package app.briefly.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;

import app.briefly.ad.domain.CardRole;
import app.briefly.ad.domain.Genre;
import app.briefly.ad.domain.TemplateType;
import app.briefly.ad.domain.look.CreativeChoice.Direction;

/** 종류별 정책이 새 유스케이스로 흩어지거나 코드에 전체 경로가 늘면 실패한다. */
@AnalyzeClasses(packages = "app.briefly", importOptions = ImportOption.DoNotIncludeTests.class)
class ObjectDesignTest {
	private static final Set<String> GENRE_POLICIES = Set.of(
			"app.briefly.ad.domain.look.CardStyle", // 분위기 자동 선택
			"app.briefly.ad.domain.Genre", // 장르 정책 자체
			"app.briefly.ad.domain.Brief", // 저장 값의 장르 기본값
			"app.briefly.ad.domain.brief.BriefAssembly", // 새 브리프의 장르 기본값
			"app.briefly.ad.domain.brief.BriefResolver", // 장르별 추천 답
			"app.briefly.ad.domain.check.ComplianceProfile"); // 장르별 법규
	private static final Set<String> DIRECTION_POLICIES = Set.of(
			"app.briefly.ad.domain.look.CreativeChoice", // 방향 정책을 가진 값
			"app.briefly.ad.domain.CardFlow", // 방향별 카드 흐름
			"app.briefly.ad.adapter.out.ai.CreativeChoiceText"); // 방향별 AI 지시문

	// 틀 상수는 틀 자체·혼합형 흐름·장르 기본값·주제 브리프 기본값에서만 고른다.
	private static final Set<String> TEMPLATE_POLICIES = Set.of(
			"app.briefly.ad.domain.TemplateType", // 틀별 제작 정책
			"app.briefly.ad.domain.MixedFlow", // 혼합형 흐름·규격·검사
			"app.briefly.ad.domain.Genre", // 장르별 기본 틀
			"app.briefly.ad.domain.brief.BriefAssembly"); // 주제 정보글의 기본 틀
	// 카드 역할 상수는 역할 정책 자체·카드 흐름(구성)·자료별 카드·역할별 글 검사·역할별 HTML에서만 고른다.
	// 렌더링·사진·AI 지시문은 CardRole의 정책 메서드(fixedLayout·carriesProduct·bleedsPhoto 등)를 쓴다.
	private static final Set<String> ROLE_POLICIES = Set.of(
			"app.briefly.ad.domain.CardRole", // 역할별 정책 자체
			"app.briefly.ad.domain.TemplateType", // 틀별 카드 구성
			"app.briefly.ad.domain.CardFlow", // 방향별 카드 흐름
			"app.briefly.ad.domain.MixedFlow", // 혼합형 카드 구성
			"app.briefly.ad.domain.MixedLayout", // 혼합형에서 빠진 카드 안내
			"app.briefly.ad.domain.AdSubject", // 주제 정보글 카드 구성
			"app.briefly.ad.domain.context.ComparisonMaterial", // 비교 자료를 싣는 카드
			"app.briefly.ad.domain.context.OfferMaterial", // 혜택 자료를 싣는 카드
			"app.briefly.ad.domain.context.ReviewMaterial", // 후기 자료를 싣는 카드
			"app.briefly.ad.domain.check.CopyValidator", // 역할별 글 검사
			"app.briefly.ad.domain.check.CopyQuality", // 역할별 제작 품질 검사
			"app.briefly.ad.domain.check.FallbackEdits", // 역할별 대체 글 (CopyFallback에서 나눔)
			"app.briefly.ad.domain.write.CopyNormalizer", // 상세 카드 칸 정리 (도메인으로 옮김)
			"app.briefly.ad.adapter.out.render.CardHtml", // 기본 틀의 역할별 표시
			"app.briefly.ad.adapter.out.render.MixedCardHtml"); // 혼합형의 역할별 칸
	// 종류 자체를 묻는 메서드는 틀 자체와 혼합형 흐름만 쓴다. 나머지는 차이를 묻는 정책을 쓴다.
	private static final Set<String> TEMPLATE_KIND_QUESTIONS = Set.of("mixed");
	private static final Set<String> TEMPLATE_KIND_POLICIES = Set.of(
			"app.briefly.ad.domain.TemplateType",
			"app.briefly.ad.domain.MixedFlow");

	@ArchTest
	static void enumConstantsStayInPolicies(JavaClasses imported) {
		classes().should(new ArchCondition<JavaClass>("종류 상수는 정해진 정책에서만 접근한다") {
			@Override
			public void check(JavaClass item, ConditionEvents events) {
				for (var access : item.getFieldAccessesFromSelf()) {
					String owner = access.getTarget().getOwner().getName();
					String field = access.getTarget().getName();
					boolean genre = owner.equals(Genre.class.getName()) && names(Genre.values()).contains(field);
					boolean direction = owner.equals(Direction.class.getName()) && names(Direction.values()).contains(field);
					boolean template = owner.equals(TemplateType.class.getName()) && names(TemplateType.values()).contains(field);
					boolean role = owner.equals(CardRole.class.getName()) && names(CardRole.values()).contains(field);
					if (!genre && !direction && !template && !role) continue;
					// javac가 enum switch용으로 만드는 중첩 클래스도 소속 정책의 허용 목록을 따른다.
					String origin = item.getName().split("\\$", 2)[0];
					boolean allowed = genre ? GENRE_POLICIES.contains(origin)
							: direction ? DIRECTION_POLICIES.contains(origin)
							: template ? TEMPLATE_POLICIES.contains(origin) : ROLE_POLICIES.contains(origin);
					events.add(new SimpleConditionEvent(access, allowed, access.getDescription()));
				}
			}
		}).check(imported);
	}

	@ArchTest
	static void templateKindQuestionsStayInPolicies(JavaClasses imported) {
		classes().should(new ArchCondition<JavaClass>("틀의 종류 질문은 정해진 정책에서만 호출한다") {
			@Override
			public void check(JavaClass item, ConditionEvents events) {
				for (var call : item.getCodeUnitAccessesFromSelf()) {
					if (!call.getTarget().getOwner().getName().equals(TemplateType.class.getName())
							|| !TEMPLATE_KIND_QUESTIONS.contains(call.getTarget().getName())) continue;
					String origin = item.getName().split("\\$", 2)[0];
					events.add(new SimpleConditionEvent(call, TEMPLATE_KIND_POLICIES.contains(origin), call.getDescription()));
				}
			}
		}).check(imported);
	}

	@ArchTest
	static void domainDoesNotReadCurrentTime(JavaClasses imported) {
		classes().that().resideInAPackage("app.briefly..domain..")
				.should(new ArchCondition<JavaClass>("현재 시각 대신 날짜·시각을 인수로 받는다") {
			@Override
			public void check(JavaClass item, ConditionEvents events) {
				for (var call : item.getMethodCallsFromSelf()) {
					String owner = call.getTarget().getOwner().getName();
					String name = call.getTarget().getName();
					boolean current = owner.startsWith("java.time.") &&
							(name.equals("now") || owner.equals("java.time.Clock") && name.startsWith("system"))
							|| owner.equals("java.lang.System") && (name.equals("currentTimeMillis") || name.equals("nanoTime"));
					events.add(new SimpleConditionEvent(call, !current, call.getDescription()));
				}
			}
		}).check(imported);
	}

	/** 모든 업무 record의 컬렉션에 입력 변경·접근자 변경을 실제로 시도한다. 새 값도 자동으로 검사한다. */
	@ArchTest
	@SuppressWarnings("unchecked") // 수정 차단을 확인하려고 제네릭 요소 타입을 지운다
	static void domainRecordsOwnTheirCollections(JavaClasses imported) throws Exception {
		for (JavaClass item : imported) {
			if (!item.getPackageName().contains(".domain")) continue;
			Class<?> type = Class.forName(item.getName());
			if (!type.isRecord()) continue;
			var components = type.getRecordComponents();
			if (Arrays.stream(components).noneMatch(c -> java.util.Collection.class.isAssignableFrom(c.getType())
					|| Map.class.isAssignableFrom(c.getType()))) continue;
			Object[] args = new Object[components.length];
			for (int i = 0; i < components.length; i++) args[i] = recordInput(type, components[i]);
			var ctor = type.getDeclaredConstructor(Arrays.stream(components).map(c -> c.getType()).toArray(Class<?>[]::new));
			ctor.setAccessible(true);
			Object value = ctor.newInstance(args);
			for (int i = 0; i < components.length; i++) {
				var accessor = components[i].getAccessor();
				accessor.setAccessible(true);
				Object exposed = accessor.invoke(value);
				String place = type.getName() + "." + components[i].getName();
				if (args[i] instanceof java.util.Collection<?> input && exposed instanceof java.util.Collection<?> output) {
					var before = new ArrayList<>(output);
					input.clear();
					((java.util.Collection<Object>) input).add(null);
					assertThat(new ArrayList<>(output)).as(place + " 입력 사본").isEqualTo(before);
					org.assertj.core.api.Assertions.assertThatThrownBy(() -> ((java.util.Collection<Object>) output).add(null))
							.as(place + " 접근자 수정 금지").isInstanceOf(UnsupportedOperationException.class);
				} else if (args[i] instanceof Map<?, ?> input && exposed instanceof Map<?, ?> output) {
					var before = new java.util.HashMap<>(output);
					input.clear();
					((Map<Object, Object>) input).put(null, null);
					assertThat(output).as(place + " 입력 사본").isEqualTo(before);
					org.assertj.core.api.Assertions.assertThatThrownBy(() -> ((Map<Object, Object>) output).put(null, null))
							.as(place + " 접근자 수정 금지").isInstanceOf(UnsupportedOperationException.class);
				}
			}
		}
	}

	private static Object recordInput(Class<?> record, java.lang.reflect.RecordComponent component) {
		Class<?> type = component.getType();
		if (type == java.util.List.class) {
			// 비교 자료는 생성 시 두 제품을 요구한다. 나머지는 빈 목록도 올바른 값이다.
			if (record.getName().endsWith("CreativeEvidence$Comparison")) return new ArrayList<>(java.util.List.of(
					new app.briefly.ad.domain.look.CreativeEvidence.Item(new java.util.UUID(0, 1), "a"),
					new app.briefly.ad.domain.look.CreativeEvidence.Item(new java.util.UUID(0, 2), "b")));
			return new ArrayList<>();
		}
		if (type == Set.class) {
			var set = new java.util.HashSet<>();
			if (record.getName().endsWith("CreativeChoice")) set.add(app.briefly.ad.domain.look.CreativeChoice.Preference.BIG_PHOTO);
			return set;
		}
		if (type == Map.class) return new java.util.HashMap<>();
		if (type == String.class) return component.getName().equals("version") ? null : "값";
		if (type == int.class) return 1;
		if (type == long.class) return 1L;
		if (type == boolean.class) return true;
		if (type.isEnum()) return type.getEnumConstants()[0];
		if (type == java.time.LocalDate.class) return java.time.LocalDate.of(2026, 10, 22);
		return null;
	}

	private static Set<String> names(Enum<?>[] values) {
		return Arrays.stream(values).map(Enum::name).collect(Collectors.toSet());
	}

	@Test
	void templateNamesAreNotComparedAsStrings() throws IOException {
		Path source = Path.of(System.getProperty("briefly.repoRoot", ".."), "backend/src/main/java");
		// 틀은 문자열("APP_SHOWCASE")로 묻지 않고 TemplateType 정책 메서드로 묻는다
		var literals = Arrays.stream(TemplateType.values()).map(t -> "\"" + t.name() + "\"").toList();
		var violations = new ArrayList<String>();
		try (var files = Files.walk(source)) {
			for (Path file : files.filter(p -> p.toString().endsWith(".java")).sorted().toList()) {
				int number = 0;
				for (String line : Files.readAllLines(file)) {
					number++;
					for (String literal : literals)
						if (line.contains(literal)) violations.add(source.relativize(file) + ":" + number + " " + line.strip());
				}
			}
		}
		assertThat(violations).as("틀 이름 문자열 대신 TemplateType 정책을 쓴다").isEmpty();
	}

	@Test
	void automaticRulesAreNotComparedAsStrings() throws IOException {
		Path source = Path.of(System.getProperty("briefly.repoRoot", ".."), "backend/src/main/java");
		var violations = new ArrayList<String>();
		// 표시용 label이나 ruleName도 자동 규칙을 고르는 데 쓰지 않는다.
		Pattern comparison = Pattern.compile("(?:rule|ruleLabel|ruleName)\\(\\)\\s*\\.\\s*(?:equals|contains)\\(\\s*\""
				+ "|\"[^\"]*\"\\s*\\.equals\\(\\s*[^;]*\\.rule\\(\\)"
				+ "|case\\s+\"[^\"]*\"");
		try (var files = Files.walk(source)) {
			for (Path file : files.filter(p -> p.toString().endsWith(".java")).toList()) {
				String code = Files.readString(file);
				// 문자열 switch 자체는 허용하되 자동 규칙의 표시 이름으로 분기하지 못하게 한다.
				var matches = comparison.matcher(code);
				while (matches.find()) {
					String match = matches.group();
					if (match.startsWith("case ") && Arrays.stream(app.briefly.ad.domain.check.CopyRule.values())
							.noneMatch(rule -> match.contains("\"" + rule.label() + "\""))) continue;
					violations.add(source.relativize(file) + ": " + match);
				}
			}
		}
		assertThat(violations).as("자동 검사 규칙은 표시 글자 대신 enum으로 비교한다").isEmpty();
	}

	@Test
	void mainSourcesUseImportsInsteadOfQualifiedNames() throws IOException {
		Path source = Path.of(System.getProperty("briefly.repoRoot", ".."), "backend/src/main/java");
		assertThat(source).isDirectory();
		// 기존 예외: 같은 컨트롤러의 API 입력 record도 DeleteAccount다. 이름을 바꾸면 API 규격이 달라진다.
		Map<String, String> exceptions = Map.of("app/briefly/account/adapter/in/web/MeController.java",
				"app.briefly.account.application.DeleteAccount");
		var violations = new ArrayList<String>();
		try (var files = Files.walk(source)) {
			for (Path file : files.filter(p -> p.toString().endsWith(".java")).sorted().toList()) {
				int number = 0;
				for (String line : Files.readAllLines(file)) {
					number++;
					String code = line.stripLeading();
					if (code.startsWith("package ") || code.startsWith("import ")) continue;
					String allowed = exceptions.get(source.relativize(file).toString().replace('\\', '/'));
					if (allowed != null) code = code.replaceAll(Pattern.quote(allowed) + "\\b", "DeleteAccount");
					if (code.contains("app.briefly.") || Pattern.compile("java\\.(?:util|time|io)\\.[A-Z]").matcher(code).find()) violations.add(source.relativize(file) + ":" + number + " " + line.strip());
				}
			}
		}
		assertThat(violations).as("전체 경로 대신 import를 쓴다 (이름 충돌 예외만 허용)").isEmpty();
	}
}
