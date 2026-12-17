package app.adcheck.platform.health;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;

import javax.sql.DataSource;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 상태 확인 (배포한 곳의 health check가 부른다). 로그인 없이 열린다.
 * 앱이 떴고 DB에 닿으면 200, 닿지 않으면 503. 버전·주소·오류 내용 같은 안쪽 정보는 내보내지 않는다.
 * 연결 풀이 다 차면 연결을 얻는 데만 오래(기본 30초) 걸리므로, 연결 얻기까지 합쳐 LIMIT 안에 답이 없으면 503을 준다.
 * DB에 묻는 일은 한 번에 하나만 한다: 확인 요청이 겹치면 이미 묻고 있는 결과를 함께 기다린다 (스레드·연결이 쌓이지 않게).
 */
@RestController
public class HealthController {

	private static final Logger log = LoggerFactory.getLogger(HealthController.class);
	private static final int DB_TIMEOUT_SECONDS = 2;
	/** 연결 얻기와 확인을 합친 시간 한도 */
	private static final Duration LIMIT = Duration.ofSeconds(3);

	private final DataSource dataSource;
	private final Duration limit;
	/** 지금 DB에 묻고 있는 확인 (없거나 끝났으면 새로 묻는다) */
	private final AtomicReference<CompletableFuture<Boolean>> inFlight = new AtomicReference<>();

	@Autowired
	public HealthController(DataSource dataSource) {
		this(dataSource, LIMIT);
	}

	HealthController(DataSource dataSource, Duration limit) {
		this.dataSource = dataSource;
		this.limit = limit;
	}

	public record Health(String status) {
	}

	@GetMapping("/api/public/health")
	public ResponseEntity<Health> health() {
		boolean up = databaseReachable();
		return ResponseEntity.status(up ? HttpStatus.OK : HttpStatus.SERVICE_UNAVAILABLE)
				.cacheControl(CacheControl.noStore())
				.body(new Health(up ? "ok" : "unavailable"));
	}

	private boolean databaseReachable() {
		CompletableFuture<Boolean> check = inFlight.get();
		if (check == null || check.isDone()) {
			var fresh = new CompletableFuture<Boolean>();
			if (inFlight.compareAndSet(check, fresh)) {
				Thread.ofVirtual().name("health-check").start(() -> fresh.complete(ask()));
				check = fresh;
			} else {
				check = inFlight.get();
			}
		}
		try {
			return check.get(limit.toMillis(), TimeUnit.MILLISECONDS);
		} catch (TimeoutException e) {
			log.warn("상태 확인: DB 답이 {}초 안에 오지 않음", limit.toSeconds());
			return false;
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			return false;
		} catch (ExecutionException e) {
			return false;
		}
	}

	private boolean ask() {
		try (Connection c = dataSource.getConnection()) {
			return c.isValid(DB_TIMEOUT_SECONDS);
		} catch (SQLException e) {
			// 오류 내용에 접속 정보가 섞일 수 있어 종류만 남긴다
			log.warn("상태 확인: DB에 닿지 않음 ({})", e.getClass().getSimpleName());
			return false;
		} catch (RuntimeException e) {
			log.warn("상태 확인: DB 확인 실패 ({})", e.getClass().getSimpleName());
			return false;
		}
	}
}
