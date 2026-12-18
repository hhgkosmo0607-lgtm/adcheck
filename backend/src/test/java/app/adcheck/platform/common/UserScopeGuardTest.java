package app.adcheck.platform.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

import app.adcheck.shared.domain.UserId;

/**
 * 사용자 분리 공통 계층을 우회하는 코드를 막는다.
 * 사용자 데이터 테이블은 UserScopedJdbc로만 접근하고, JdbcClient를 직접 쓰는 곳은 아래 허용 목록뿐이다.
 */
class UserScopeGuardTest {

	/** 사용자 조건 없이 써야 하는 곳: 공통 계층 자체, 작업 대기열(모든 사용자의 작업을 꺼냄), 운영자 설정표, 첫 로그인 시 회원 생성 */
	static final Set<Path> ALLOWED = Set.of(
			Path.of("app/adcheck/platform/common/UserScopedJdbc.java"),
			Path.of("app/adcheck/platform/job/JobQueue.java"),
			// 작업 안에서 저장하기 전에 그 작업 줄(작업 대기열)을 잠그고 표만 확인한다. 사용자 데이터는 읽지 않는다.
			Path.of("app/adcheck/platform/common/JobLeases.java"),
			Path.of("app/adcheck/catalog/adapter/out/persistence/PhotoAnalysisRepository.java"),
			Path.of("app/adcheck/platform/ai/ModelConfig.java"),
			// 제공자별 이번 달 지출 합(지출 한도 판단). 크레딧은 서비스 전체가 함께 쓰므로 모든 사용자의 기록을 더하는
			// 운영자 조회다. 합계만 읽고 개별 기록·사용자 정보는 꺼내지 않는다.
			Path.of("app/adcheck/platform/ai/ProviderSpend.java"),
			Path.of("app/adcheck/platform/security/CurrentUserResolver.java"),
			// 로그인 없는 콜백의 일회용 state 조회·소비와 만료 정리만 허용한다.
            Path.of("app/adcheck/account/adapter/out/persistence/AiOAuthStateRepository.java"),
            Path.of("app/adcheck/publishing/adapter/out/persistence/OAuthStateRepository.java"));

	@Test
	void onlyAllowedClassesUseJdbcClientDirectly() throws IOException {
		List<String> offenders;
		Path sourceRoot = Path.of("src/main/java");
		// 확인 방법: 다른 패키지에 JdbcClient를 쓰는 JobQueue.java를 임시로 만들면 이 검사가 실패해야 한다.
		// 확인 뒤 임시 파일을 지운다. 파일 이름이 같아도 패키지 경로가 다르면 허용하지 않는다.
		try (Stream<Path> files = Files.walk(sourceRoot)) {
			offenders = files.filter(p -> p.toString().endsWith(".java"))
					.filter(p -> !ALLOWED.contains(sourceRoot.relativize(p)))
					.filter(p -> read(p).contains("JdbcClient"))
					.map(Path::toString).toList();
		}
		assertThat(offenders).as("JdbcClient 직접 사용 (UserScopedJdbc를 쓰세요)").isEmpty();
	}

	@Test
	void queryWithoutUserConditionIsRejected() {
		var scoped = new UserScopedJdbc(JdbcClient.create(new org.springframework.jdbc.datasource.SimpleDriverDataSource()));
		var user = new UserId(UUID.randomUUID());
		assertThatThrownBy(() -> scoped.sql(user, "select * from brands"))
				.isInstanceOf(IllegalArgumentException.class);
	}

	private static String read(Path p) {
		try {
			return Files.readString(p);
		} catch (IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
	}
}
