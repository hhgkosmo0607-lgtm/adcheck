package app.adcheck.catalog.application;

import java.util.List;

import app.adcheck.catalog.domain.FactClashes.Clash;
import app.adcheck.shared.domain.error.ConflictException;

/** 확정하려는 사실이 이미 확정된 사실과 값이 다르다. 화면이 짝을 보여 주고 고르게 한다 (409). */
public class FactClashException extends ConflictException {

	private final transient List<Clash> clashes;

	public FactClashException(List<Clash> clashes) {
		super("이미 확정된 사실과 값이 달라요. 새 값으로 바꿀지, 지금 값을 유지할지 골라주세요");
		this.clashes = List.copyOf(clashes);
	}

	public List<Clash> clashes() {
		return clashes;
	}
}
