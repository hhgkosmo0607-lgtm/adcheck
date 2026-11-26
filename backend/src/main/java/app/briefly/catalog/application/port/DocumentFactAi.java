package app.briefly.catalog.application.port;

import java.util.List;

import app.briefly.catalog.domain.DocumentFacts;
import app.briefly.shared.domain.ai.LlmUsage;

/** 문서의 쪽 묶음에서 사실 후보(문장·인용·위치)를 뽑는 AI. 후보를 믿을지는 DocumentFacts가 정한다. */
public interface DocumentFactAi {

	Extracted extract(String productName, String fileName, List<DocumentFacts.Page> pages);

	record Extracted(List<DocumentFacts.Proposal> proposals, LlmUsage usage) {
		public Extracted {
			proposals = List.copyOf(proposals);
		}
	}
}
