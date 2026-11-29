package app.adcheck.catalog.application.port;

import java.util.List;

import app.adcheck.catalog.domain.DocumentFacts;
import app.adcheck.shared.domain.ai.LlmUsage;

/**
 * 문서의 쪽 묶음에서 사실 후보(문장·인용·위치)를 뽑는 AI. 후보를 믿을지는 DocumentFacts가 정한다.
 * usages는 이 호출의 사용량 줄 전부(예비로 넘기기 전에 실패한 시도 포함). 실패 예외는 UsageCarrying으로 실패한 시도의 줄을 지닌다.
 */
public interface DocumentFactAi {

	/** 제품 하나에 올린 문서: 그 제품에 대한 사실만 뽑는다 */
	Extracted extract(String productName, String fileName, List<DocumentFacts.Page> pages);

	/**
	 * 브랜드에 한꺼번에 올린 문서: 사실마다 어느 제품의 것인지 제품 이름을 붙여 뽑는다.
	 *
	 * @param products 브랜드에 이미 있는 제품 이름. 같은 제품이면 이 이름을 그대로 쓰게 한다
	 */
	Sorted sort(String brandName, List<String> products, String fileName, List<DocumentFacts.Page> pages);

	record Extracted(List<DocumentFacts.Proposal> proposals, List<LlmUsage> usages) {
		public Extracted {
			proposals = List.copyOf(proposals);
			usages = List.copyOf(usages);
		}
	}

	/** @param product AI가 붙인 제품 이름. 특정 제품이 아니면 비어 있을 수 있다 */
	record Placed(String product, DocumentFacts.Proposal proposal) {
	}

	record Sorted(List<Placed> proposals, List<LlmUsage> usages) {
		public Sorted {
			proposals = List.copyOf(proposals);
			usages = List.copyOf(usages);
		}
	}
}
