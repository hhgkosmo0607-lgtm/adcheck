package app.briefly.support;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;

import javax.sql.DataSource;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;

/** Docker 없이 진짜 PostgreSQL을 띄운다. 테스트는 JVM당 하나를 공유한다. */
public final class EmbeddedDatabase {

	private static EmbeddedPostgres shared;

	private EmbeddedDatabase() {
	}

	public static synchronized DataSource forTests() {
		if (shared == null) {
			try {
				shared = EmbeddedPostgres.builder().start();
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
			Runtime.getRuntime().addShutdownHook(new Thread(() -> {
				try {
					shared.close();
				} catch (IOException ignored) {
				}
			}));
		}
		return shared.getPostgresDatabase();
	}

	/** 로컬 개발용: data/pg 에 데이터를 남겨 재시작해도 유지한다. */
	public static DataSource persistent(Path dir, int port) {
		try {
			var pg = EmbeddedPostgres.builder().setDataDirectory(dir).setCleanDataDirectory(false).setPort(port).start();
			Runtime.getRuntime().addShutdownHook(new Thread(() -> {
				try {
					pg.close();
				} catch (IOException ignored) {
				}
			}));
			return pg.getPostgresDatabase();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
