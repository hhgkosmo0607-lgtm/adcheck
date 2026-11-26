package app.briefly.ad.application.content;

import java.util.List;

import app.briefly.ad.domain.check.Problem;

/** 직접 고친 문장의 저장 결과. 확인·거절은 예외 없이 돌려준다. */
public sealed interface EditResult permits Saved, EditResult.NeedsConfirmation, EditResult.Rejected {
	record NeedsConfirmation(String message, List<Problem> problems, List<Problem> warnings) implements EditResult {
		public NeedsConfirmation {
			problems = List.copyOf(problems);
			warnings = List.copyOf(warnings);
		}
	}

	record Rejected(String message, List<Problem> problems, List<Problem> warnings) implements EditResult {
		public Rejected {
			problems = List.copyOf(problems);
			warnings = List.copyOf(warnings);
		}
	}
}
