package app.adcheck.platform.health;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.PrintWriter;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Logger;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class HealthControllerTest {

	@Test
	void databaseDownGives503WithoutDetails() {
		var response = new HealthController(new FakeDataSource(() -> {
			throw new SQLException("jdbc:postgresql://secret-host/db password=hunter2");
		})).health();

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
		assertThat(response.getBody()).isEqualTo(new HealthController.Health("unavailable"));
		assertThat(String.valueOf(response.getBody())).doesNotContain("secret-host", "hunter2");
	}

	@Test
	void fullPoolAnswers503WithinTheLimitInsteadOfWaitingForAConnection() throws Exception {
		// 연결 풀이 다 차면 getConnection이 오래(기본 30초) 기다린다
		var release = new CountDownLatch(1);
		var calls = new AtomicInteger();
		var controller = new HealthController(new FakeDataSource(() -> {
			calls.incrementAndGet();
			try {
				release.await(10, TimeUnit.SECONDS);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
			throw new SQLException("pool timeout");
		}), Duration.ofMillis(300));
		try {
			long started = System.nanoTime();
			var first = controller.health();
			assertThat(Duration.ofNanos(System.nanoTime() - started)).isLessThan(Duration.ofSeconds(3));
			assertThat(first.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);

			// 확인 요청이 쌓여도 DB에 묻는 것은 하나뿐이다 (스레드·연결을 더 먹지 않는다)
			var more = new ArrayList<CompletableFuture<HttpStatus>>();
			for (int i = 0; i < 20; i++) {
				more.add(CompletableFuture.supplyAsync(() -> (HttpStatus) controller.health().getStatusCode()));
			}
			for (var f : more) assertThat(f.get(5, TimeUnit.SECONDS)).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
			assertThat(calls.get()).isEqualTo(1);
		} finally {
			release.countDown();
		}
	}

	@Test
	void healthyDatabaseGives200() {
		var response = new HealthController(new FakeDataSource(() -> Proxy.newProxyInstance(
				Connection.class.getClassLoader(), new Class<?>[] { Connection.class },
				(proxy, method, args) -> switch (method.getName()) {
					case "isValid" -> true;
					case "close" -> null;
					default -> throw new UnsupportedOperationException(method.getName());
				}))).health();
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
	}

	interface ConnectionSource {
		Object get() throws SQLException;
	}

	private record FakeDataSource(ConnectionSource source) implements DataSource {
		@Override public Connection getConnection() throws SQLException { return (Connection) source.get(); }
		@Override public Connection getConnection(String u, String p) throws SQLException { return getConnection(); }
		@Override public PrintWriter getLogWriter() { return null; }
		@Override public void setLogWriter(PrintWriter out) { }
		@Override public void setLoginTimeout(int seconds) { }
		@Override public int getLoginTimeout() { return 0; }
		@Override public Logger getParentLogger() { return Logger.getGlobal(); }
		@Override public <T> T unwrap(Class<T> iface) { return null; }
		@Override public boolean isWrapperFor(Class<?> iface) { return false; }
	}
}
