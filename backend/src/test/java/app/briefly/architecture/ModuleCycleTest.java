package app.briefly.architecture;

import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/** A5 모듈 사이 순환은 예외 없이 금지한다. */
@AnalyzeClasses(packages = "app.briefly", importOptions = ImportOption.DoNotIncludeTests.class)
class ModuleCycleTest {
	@ArchTest
	static final ArchRule modulesAreFreeOfCycles = slices().matching("app.briefly.(*)..")
			.should().beFreeOfCycles().as("A5 모듈 사이 순환 없음");
}
