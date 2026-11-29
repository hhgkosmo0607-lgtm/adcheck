package app.adcheck.page.application.port;

import java.util.List;

import app.adcheck.ad.domain.context.AdContext;
import app.adcheck.page.domain.Block;
import app.adcheck.page.domain.Finding;
import app.adcheck.page.domain.PageDraft;
import app.adcheck.page.domain.PageKind;
import app.adcheck.page.domain.PageOptions;
import app.adcheck.shared.domain.ai.LlmUsage;

/** 글을 쓰고, 걸린 블록을 다시 쓰고, 뜻이 사실과 같은지 보는 AI. */
public interface PageWriterAi {

	Written write(PageKind kind, AdContext context, PageOptions options);

	/** 규칙 검수에 걸린 블록만 다시 쓴다 */
	Repaired repair(AdContext context, PageDraft draft, List<Finding> failed);

	/** 숫자 없이 뜻이 사실과 다른 문장을 찾는다 */
	Reviewed review(AdContext context, PageDraft draft);

	record Written(PageDraft draft, LlmUsage usage) {
	}

	/** 다시 쓴 블록 하나 */
	record Fix(int sectionIndex, int blockIndex, Block block) {
	}

	record Repaired(List<Fix> fixes, LlmUsage usage) {
		public Repaired {
			fixes = List.copyOf(fixes);
		}
	}

	/** AI가 인용한 문장과 그 문제 */
	record Remark(String sentence, String problem) {
	}

	record Reviewed(List<Remark> remarks, LlmUsage usage) {
		public Reviewed {
			remarks = List.copyOf(remarks);
		}
	}
}
