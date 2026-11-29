package app.adcheck.ad.domain.brief;

import java.util.List;

import app.adcheck.ad.domain.Goal;
import app.adcheck.ad.domain.TemplateType;

/** 요청 문장에서 AI가 뽑은 값. 사실은 번호로만 받는다. */
public record BriefExtraction(Goal goal, TemplateType template, String keyFactCode, List<String> notes) {
	public BriefExtraction {
		notes = notes == null ? null : List.copyOf(notes);
	}

	public static BriefExtraction none() {
		return new BriefExtraction(null, null, null, List.of());
	}
}
