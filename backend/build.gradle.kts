plugins {
	java
	id("org.springframework.boot") version "4.1.1"
	id("io.spring.dependency-management") version "1.1.7"
}

group = "app.adcheck"
version = "0.0.1-SNAPSHOT"

java {
	toolchain {
		languageVersion = JavaLanguageVersion.of(25)
	}
}

repositories {
	mavenCentral()
}

dependencies {
	implementation("org.springframework.boot:spring-boot-starter-flyway")
	implementation("org.springframework.boot:spring-boot-starter-jdbc")
	implementation("org.springframework.boot:spring-boot-starter-security")
	implementation("org.springframework.boot:spring-boot-starter-security-oauth2-resource-server")
	implementation("org.springframework.boot:spring-boot-starter-validation")
	implementation("org.springframework.boot:spring-boot-starter-webmvc")
	implementation("org.springframework.boot:spring-boot-starter-restclient")
	implementation("org.flywaydb:flyway-database-postgresql")
	implementation("org.springdoc:springdoc-openapi-starter-webmvc-api:3.3.0")
	// 카드 렌더링 (HTML/CSS → 4:5 JPEG)
	implementation("com.microsoft.playwright:playwright:1.65.2")
	// Claude 직접 호출 (Messages API). OpenAI·자체 GPU는 기존 chat/completions 경로를 쓴다 (docs/ai-routing.md 4장)
	implementation("com.anthropic:anthropic-java:3.24.0")
	// 자료 문서(PDF)에서 쪽별 글 뽑기 (docs/store-flow.md 3장). DOCX·PPTX·XLSX는 zip 안의 XML을 직접 읽어 따로 더하지 않는다
	implementation("org.apache.pdfbox:pdfbox:3.0.8")
	runtimeOnly("org.postgresql:postgresql")

	testImplementation("org.springframework.boot:spring-boot-starter-flyway-test")
	testImplementation("org.springframework.boot:spring-boot-starter-jdbc-test")
	testImplementation("org.springframework.boot:spring-boot-starter-security-oauth2-resource-server-test")
	testImplementation("org.springframework.boot:spring-boot-starter-security-test")
	testImplementation("org.springframework.boot:spring-boot-starter-validation-test")
	testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
	// Docker 없이 진짜 PostgreSQL로 테스트·로컬 실행 (bootTestRun)
	testImplementation("io.zonky.test:embedded-postgres:2.2.3")
	testImplementation(enforcedPlatform("io.zonky.test.postgres:embedded-postgres-binaries-bom:18.6.0"))
	// 클린 아키텍처 계층 규칙 검사 (docs/design/architecture.md 4장)
	testImplementation("com.tngtech.archunit:archunit-junit5:1.5.1")
	testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<Test> {
	useJUnitPlatform {
		// 실제 AI(-Plive)·렌더링(-Prender)·공개 예시 덮어쓰기(-Pexamples)는 따로 고른다
		if (name == "test") {
			if (!project.hasProperty("live")) excludeTags("live")
			if (!project.hasProperty("render")) excludeTags("render")
			if (!project.hasProperty("examples")) excludeTags("examples")
			excludeTags("openapi")
		}
	}
	systemProperty("adcheck.repoRoot", rootDir.parentFile.absolutePath)
	project.findProperty("only")?.let { systemProperty("adcheck.live.only", it) }
	testLogging {
		showStandardStreams = project.hasProperty("live")
		events("failed")
		exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
	}
}

// 화면 타입 생성용 OpenAPI 문서: ../web/src/api/openapi.json
tasks.register<Test>("exportOpenApi") {
	description = "Writes the OpenAPI document for the web client"
	group = "adcheck"
	testClassesDirs = sourceSets["test"].output.classesDirs
	classpath = sourceSets["test"].runtimeClasspath
	useJUnitPlatform { includeTags("openapi") }
	systemProperty("adcheck.repoRoot", rootDir.parentFile.absolutePath)
	outputs.upToDateWhen { false }
}
