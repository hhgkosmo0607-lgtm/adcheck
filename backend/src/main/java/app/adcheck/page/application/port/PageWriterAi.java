package app.adcheck.page.application.port;

import java.util.List;

import app.adcheck.catalog.application.api.ProductSheet;
import app.adcheck.page.domain.Block;
import app.adcheck.page.domain.Finding;
import app.adcheck.page.domain.PageDraft;
import app.adcheck.page.domain.PageKind;
import app.adcheck.page.domain.PageOptions;
import app.adcheck.shared.domain.ai.LlmUsage;

/**
 * 글을 쓰고, 걸린 블록을 다시 쓰고, 뜻이 사실과 같은지 보는 AI.
 * 결과의 usages는 이 호출의 사용량 줄 전부다 (예비로 넘기기 전에 실패한 시도 포함).
 * 실패하면 던지는 예외가 UsageCarrying으로 실패한 시도의 줄을 지닌다.
 */
public interface PageWriterAi {

	Written write(PageKind kind, ProductSheet context, PageOptions options);

	/** 규칙 검수에 걸린 블록만 다시 쓴다 */
	Repaired repair(ProductSheet context, PageDraft draft, List<Finding> failed);

	/** 숫자 없이 뜻이 사실과 다른 문장을 찾는다 */
	Reviewed review(ProductSheet context, PageDraft draft);

	record Written(PageDraft draft, List<LlmUsage> usages) {
		public Written {
			usages = List.copyOf(usages);
		}
	}

	/** 다시 쓴 블록 하나 */
	record Fix(int sectionIndex, int blockIndex, Block block) {
	}

	record Repaired(List<Fix> fixes, List<LlmUsage> usages) {
		public Repaired {
			fixes = List.copyOf(fixes);
			usages = List.copyOf(usages);
		}
	}

	/** AI가 인용한 문장과 그 문제 */
	record Remark(String sentence, String problem) {
	}

	record Reviewed(List<Remark> remarks, List<LlmUsage> usages) {
		public Reviewed {
			remarks = List.copyOf(remarks);
			usages = List.copyOf(usages);
		}
	}
}
