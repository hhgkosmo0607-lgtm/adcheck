package app.adcheck.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/**
 * 클린 아키텍처 규칙 (docs/design/architecture.md 4장). 위반은 모두 바로 실패한다.
 * A6(JdbcClient 직접 사용 허용 목록)은 platform/common/UserScopeGuardTest가 맡는다.
 */
@AnalyzeClasses(packages = "app.adcheck", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

	static final String[] FRAMEWORKS = { "org.springframework..", "jakarta..", "java.sql..", "javax.sql..",
			"tools.jackson..", "com.fasterxml..", "java.net.http..", "com.microsoft.playwright..", "org.postgresql..",
			"java.awt..", "javax.imageio.." };

	@ArchTest
	static final ArchRule a1_domainIsPure = noClasses().that().resideInAPackage("app.adcheck..domain..")
			.should().dependOnClassesThat().resideInAnyPackage(FRAMEWORKS)
			.orShould().dependOnClassesThat().resideInAnyPackage("app.adcheck..application..", "app.adcheck..adapter..",
					"app.adcheck..config..", "app.adcheck.platform..")
			.as("A1 domain은 자바 표준과 shared 값만 쓴다");

	/** 어느 업무 domain도 다른 업무 모듈의 domain을 쓰지 않는다. */
	@ArchTest
	static void a1_domainKnowsOnlyItsOwnModuleAndShared(com.tngtech.archunit.core.domain.JavaClasses classes) {
		for (String module : java.util.List.of("ad", "catalog", "publishing", "notification", "account", "page", "shared")) {
			String own = "app.adcheck." + module + ".domain";
			noClasses().that().resideInAPackage(own + "..")
					.should().dependOnClassesThat(com.tngtech.archunit.base.DescribedPredicate.describe(
							"다른 업무 모듈의 domain",
							(com.tngtech.archunit.core.domain.JavaClass c) -> c.getPackageName().startsWith("app.adcheck.")
									&& c.getPackageName().contains(".domain")
									&& !c.getPackageName().startsWith(own)
									&& !c.getPackageName().startsWith("app.adcheck.shared.domain")))
					.as("A1 " + module + ".domain은 자기 모듈과 shared만 쓴다").check(classes);
		}
	}

	@ArchTest
	static final ArchRule a2_applicationHasNoFramework = noClasses().that().resideInAPackage("app.adcheck..application..")
			.should().dependOnClassesThat().resideInAnyPackage(FRAMEWORKS)
			.orShould().dependOnClassesThat().resideInAnyPackage("app.adcheck..adapter..", "app.adcheck..config..",
					"app.adcheck.platform..")
			.as("A2 application은 스프링·DB·JSON·HTTP·adapter를 쓰지 않는다");

	@ArchTest
	static final ArchRule a3_inboundAndOutboundAdaptersAreSeparate = noClasses()
			.that().resideInAPackage("app.adcheck..adapter.in..")
			.should().dependOnClassesThat().resideInAPackage("app.adcheck..adapter.out..")
			.as("A3 adapter.in은 adapter.out을 부르지 않는다");

	@ArchTest
	static final ArchRule a3_outboundDoesNotCallInbound = noClasses()
			.that().resideInAPackage("app.adcheck..adapter.out..")
			.should().dependOnClassesThat().resideInAPackage("app.adcheck..adapter.in..")
			.as("A3 adapter.out은 adapter.in을 부르지 않는다");

	/** A4: 모듈 사이 방향 (2-1 그림). ad가 가운데, 나머지가 ad의 포트를 구현한다 */
	@ArchTest
	static final ArchRule a4_adKnowsNoOtherBusinessModule = noClasses().that().resideInAPackage("app.adcheck.ad..")
			.should().dependOnClassesThat().resideInAnyPackage("app.adcheck.catalog..", "app.adcheck.publishing..",
					"app.adcheck.notification..", "app.adcheck.account..", "app.adcheck.page..")
			.as("A4 ad는 다른 업무 모듈을 모른다");

	/**
	 * page(블로그 글·상세페이지)는 인스타 광고(ad)를 전혀 모른다. 제품 재료는 catalog의 공개 조회 api로만 읽고,
	 * 질병·치료 표현 같은 공통 낱말은 shared에서 쓴다.
	 */
	@ArchTest
	static final ArchRule a4_pageKnowsOnlyCatalogApiAndShared = noClasses().that().resideInAPackage("app.adcheck.page..")
			.should().dependOnClassesThat().resideInAnyPackage("app.adcheck.ad..", "app.adcheck.publishing..",
					"app.adcheck.notification..", "app.adcheck.account..")
			.orShould().dependOnClassesThat(com.tngtech.archunit.base.DescribedPredicate.describe(
					"catalog의 공개 조회 api 밖",
					(com.tngtech.archunit.core.domain.JavaClass c) -> c.getPackageName().startsWith("app.adcheck.catalog")
							&& !c.getPackageName().startsWith("app.adcheck.catalog.application.api")))
			.as("A4 page는 catalog.application.api·shared만 안다 (ad를 모른다)");

	@ArchTest
	static final ArchRule a4_noModuleKnowsPage = noClasses().that().resideOutsideOfPackage("app.adcheck.page..")
			.should().dependOnClassesThat().resideInAPackage("app.adcheck.page..")
			.as("A4 다른 모듈과 platform·shared는 page를 모른다");

	@ArchTest
	static final ArchRule a4_catalogDependsOnlyOnAd = noClasses().that().resideInAPackage("app.adcheck.catalog..")
			.should().dependOnClassesThat().resideInAnyPackage("app.adcheck.publishing..", "app.adcheck.notification..",
					"app.adcheck.account..")
			.as("A4 catalog는 ad·shared만 안다");

	@ArchTest
	static final ArchRule a4_publishingDependsOnlyOnAd = noClasses().that().resideInAPackage("app.adcheck.publishing..")
			.should().dependOnClassesThat().resideInAnyPackage("app.adcheck.notification..", "app.adcheck.account..")
			.orShould().dependOnClassesThat(com.tngtech.archunit.base.DescribedPredicate.describe(
					"catalog의 공개 조회 api 밖",
					(com.tngtech.archunit.core.domain.JavaClass c) -> c.getPackageName().startsWith("app.adcheck.catalog")
							&& !c.getPackageName().startsWith("app.adcheck.catalog.application.api")))
			.as("A4 publishing은 ad·shared와 catalog.application.api만 안다");

	@ArchTest
	static final ArchRule a4_notificationDoesNotKnowCatalogOrAccount = noClasses()
			.that().resideInAPackage("app.adcheck.notification..")
			.should().dependOnClassesThat().resideInAnyPackage("app.adcheck.catalog..", "app.adcheck.account..")
			.as("A4 notification은 ad·publishing·shared만 안다");

	/** A4: 다른 모듈의 안쪽(유스케이스 구현·adapter·config)은 보지 않는다. 공개 api·포트·domain 값만 */
	@ArchTest
	static void a4_onlyPublicPartsAcrossModules(com.tngtech.archunit.core.domain.JavaClasses classes) {
		for (String module : java.util.List.of("ad", "catalog", "publishing", "notification", "account", "page")) {
			String base = "app.adcheck." + module + ".";
			noClasses().that().resideOutsideOfPackages(base + ".", "app.adcheck.platform..")
					.should().dependOnClassesThat().resideInAnyPackage(base + "adapter..", base + "config..")
					.orShould().dependOnClassesThat(com.tngtech.archunit.base.DescribedPredicate.describe(
							module + ".application 중 api·port가 아닌 것",
							(com.tngtech.archunit.core.domain.JavaClass c) ->
									(c.getPackageName().equals(base + "application")
											|| c.getPackageName().startsWith(base + "application."))
									&& !c.getPackageName().equals(base + "application.api")
									&& !c.getPackageName().startsWith(base + "application.api.")
									&& !c.getPackageName().equals(base + "application.port")
									&& !c.getPackageName().startsWith(base + "application.port.")))
					.as("A4 다른 모듈은 " + module + "의 application.api·application.port·domain만 쓴다")
					.check(classes);
		}
	}

	// A5(모듈 사이 순환)는 ModuleCycleTest에서 예외 없이 검사한다

	@ArchTest
	static final ArchRule a7_controllersLiveInWebAdapters = classes()
			.that().areAnnotatedWith("org.springframework.web.bind.annotation.RestController")
			.should().resideInAPackage("app.adcheck..adapter.in.web..")
			.orShould().haveFullyQualifiedName("app.adcheck.platform.storage.PublicFileController")
			.orShould().haveFullyQualifiedName("app.adcheck.platform.health.HealthController")
			.as("A7 업무 컨트롤러는 adapter.in.web에, platform의 PublicFileController·HealthController는 예외");

	@ArchTest
	static final ArchRule a7_configurationsLiveInConfigOrPlatform = classes()
			.that().areAnnotatedWith("org.springframework.context.annotation.Configuration")
			.should().resideInAnyPackage("app.adcheck..config..", "app.adcheck.platform..")
			.as("A7 @Configuration은 config·platform에");

	@ArchTest
	static final ArchRule a8_sharedKnowsNoModule = noClasses().that().resideInAPackage("app.adcheck.shared..")
			.should().dependOnClassesThat().resideInAnyPackage("app.adcheck.ad..", "app.adcheck.catalog..",
					"app.adcheck.publishing..", "app.adcheck.notification..", "app.adcheck.account..",
					"app.adcheck.page..", "app.adcheck.platform..")
			.orShould().dependOnClassesThat().resideInAnyPackage(FRAMEWORKS)
			.as("A8 shared는 업무 모듈·platform·프레임워크를 모른다");

	@ArchTest
	static final ArchRule a8_platformKnowsOnlyShared = noClasses()
			.that().resideInAPackage("app.adcheck.platform..")
			.should().dependOnClassesThat().resideInAnyPackage("app.adcheck.ad..", "app.adcheck.catalog..",
					"app.adcheck.publishing..", "app.adcheck.notification..", "app.adcheck.account..", "app.adcheck.page..")
			.as("A8 platform은 shared만 안다");

	@ArchTest
	static final ArchRule onlyKnownTopLevelPackages = classes().that().resideInAPackage("app.adcheck..")
			.and().resideOutsideOfPackage("app.adcheck")
			.should().resideInAnyPackage("app.adcheck.ad..", "app.adcheck.catalog..", "app.adcheck.publishing..",
					"app.adcheck.notification..", "app.adcheck.account..", "app.adcheck.page..", "app.adcheck.shared..",
					"app.adcheck.platform..")
			.as("app.adcheck 바로 아래는 ad·catalog·publishing·notification·account·page·shared·platform만");
}
