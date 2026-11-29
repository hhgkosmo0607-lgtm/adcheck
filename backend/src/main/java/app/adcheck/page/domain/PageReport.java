package app.adcheck.page.domain;

import java.util.ArrayList;
import java.util.List;

/** 검수 결과. FAIL이 하나도 없어야 내보낼 수 있다. */
public record PageReport(List<Finding> findings) {

	public static final PageReport NONE = new PageReport(List.of());

	public PageReport {
		findings = findings == null ? List.of() : List.copyOf(findings);
	}

	public boolean passed() {
		return findings.stream().noneMatch(Finding::blocks);
	}

	public List<Finding> failures() {
		return findings.stream().filter(Finding::blocks).toList();
	}

	/** 사람이 확인할 표시만 (AI 의미 검수 등) */
	public List<Finding> checks() {
		return findings.stream().filter(f -> !f.blocks()).toList();
	}

	public PageReport plus(List<Finding> more) {
		var all = new ArrayList<>(findings);
		all.addAll(more);
		return new PageReport(all);
	}
}
