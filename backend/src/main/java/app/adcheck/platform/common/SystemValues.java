package app.adcheck.platform.common;

import java.util.UUID;

import org.springframework.stereotype.Component;

import app.adcheck.shared.application.port.Clock;
import app.adcheck.shared.application.port.IdGenerator;

/** 실제 시각과 새 번호. */
@Component
public class SystemValues implements Clock, IdGenerator {
	public long millis() {
		return System.currentTimeMillis();
	}

	public UUID next() {
		return UUID.randomUUID();
	}
}
