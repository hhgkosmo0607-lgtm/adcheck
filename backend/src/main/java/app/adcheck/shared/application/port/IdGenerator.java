package app.adcheck.shared.application.port;

import java.util.UUID;

/** 새 결과물 번호를 만든다. */
public interface IdGenerator {
	UUID next();
}
