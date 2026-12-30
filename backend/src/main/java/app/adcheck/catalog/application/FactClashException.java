package app.adcheck.catalog.application;

import java.util.List;

import app.adcheck.catalog.domain.FactClashes.Clash;
import app.adcheck.shared.domain.error.ConflictException;

/** 확정하려는 사실이 이미 확정된 사실과 값이 다르다. 화면이 짝을 보여 주고 고르게 한다 (409). */
public class FactClashException extends ConflictException {

	private final transient List<Clash> clashes;

	public FactClashException(List<Clash> clashes) {
		super("이미 확정한 사실과 값이 달라요. 서로 다른 것이면 둘 다 확정할 수 있어요.");
		this.clashes = List.copyOf(clashes);
	}

	public List<Clash> clashes() {
		return clashes;
	}
}
