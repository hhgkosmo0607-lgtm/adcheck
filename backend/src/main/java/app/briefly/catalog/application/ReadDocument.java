package app.briefly.catalog.application;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.UUID;
import java.util.function.Consumer;

import app.briefly.catalog.application.port.DocumentFactAi;
import app.briefly.catalog.application.port.DocumentFiles;
import app.briefly.catalog.application.port.DocumentReader;
import app.briefly.catalog.application.port.DocumentStore;
import app.briefly.catalog.application.port.ProductStore;
import app.briefly.catalog.domain.BrandFact;
import app.briefly.catalog.domain.DocumentFacts;
import app.briefly.catalog.domain.Product;
import app.briefly.catalog.domain.ProductDocument;
import app.briefly.shared.application.port.AiUsageStore;
import app.briefly.shared.domain.RetryableFailure;
import app.briefly.shared.domain.UserId;
import app.briefly.shared.domain.ai.AiUsageEntry.Outcome;
import app.briefly.shared.domain.ai.LlmUsage;
import app.briefly.shared.domain.number.KoreanNumbers;

/**
 * 문서 한 건에서 사실 뽑기: 쪽별 글 뽑기 → 12,000자씩 최대 5묶음을 AI에 보내 후보 받기 → 인용·숫자 검증 → 확정 대기로 저장.
 * 같은 문서로 다시 불려도 이미 있는 내용은 다시 넣지 않는다.
 */
public class ReadDocument {

	private final DocumentStore documents;
	private final ProductStore products;
	private final DocumentFiles files;
	private final DocumentReader reader;
	private final DocumentFactAi ai;
	private final AiUsageStore usage;
	private final DocumentFacts rules = new DocumentFacts(new KoreanNumbers());

	public ReadDocument(DocumentStore documents, ProductStore products, DocumentFiles files, DocumentReader reader, DocumentFactAi ai,
			AiUsageStore usage) {
		this.documents = documents;
		this.products = products;
		this.files = files;
		this.reader = reader;
		this.ai = ai;
		this.usage = usage;
	}

	/**
	 * @param added       새로 넣은 확정 대기 사실 수
	 * @param rejected    검증에서 버린 후보 수 (인용이 원문에 없음, 숫자가 인용에 없음, 이미 있는 내용)
	 * @param unreadPages 못 읽은 쪽 수
	 */
	public record Result(int added, int rejected, int unreadPages) {
	}

	/**
	 * @return 뽑은 결과. 그 사이 문서나 제품이 지워졌으면 null
	 * @throws DocumentReader.Unreadable 읽을 수 없는 문서 (다시 해도 같다)
	 */
	public Result read(UserId user, UUID documentId, Consumer<ProductDocument.Stage> progress) {
		ProductDocument document = documents.find(user, documentId).orElse(null);
		if (document == null) return null;
		Product product = products.find(user, document.productId()).orElse(null);
		if (product == null) return null;

		stage(user, document, ProductDocument.Stage.READ, progress);
		var text = reader.read(document.name(), files.read(document.storagePath()));

		stage(user, document, ProductDocument.Stage.EXTRACT, progress);
		var chunks = DocumentFacts.chunks(text.pages());
		var pageText = DocumentFacts.byLocator(text.pages());
		var seen = new HashSet<String>();
		products.facts(user, product.id()).forEach(f -> seen.add(DocumentFacts.squash(f.content())));
		var kept = new ArrayList<DocumentFacts.Kept>();
		var usages = new ArrayList<LlmUsage>();
		int rejected = 0;
		int pagesSent = 0;
		for (var chunk : chunks.subList(0, Math.min(chunks.size(), DocumentFacts.MAX_CHUNKS))) {
			DocumentFactAi.Extracted extracted;
			try {
				extracted = ai.extract(product.name(), document.name(), chunk);
			} catch (RuntimeException e) {
				// 첫 묶음부터 실패하면 작업 대기열이 다시 시도한다. 뒤 묶음의 실패는 앞에서 받은 것까지만 쓰고 끝낸다
				if (pagesSent == 0 || !(e instanceof RetryableFailure)) {
					usage.record(user, null, null, product.id(), usages, Outcome.FAILED);
					throw e;
				}
				break;
			}
			usages.add(extracted.usage());
			pagesSent += chunk.size();
			for (var proposal : extracted.proposals()) {
				var judged = rules.judge(proposal, pageText, seen);
				if (judged.isPresent()) kept.add(judged.get());
				else rejected++;
			}
		}
		usage.record(user, null, null, product.id(), usages, Outcome.SUCCEEDED);
		// 저장하는 사이 문서가 지워졌으면 넣지 않는다
		if (documents.find(user, documentId).isEmpty()) return null;
		for (var fact : kept) {
			products.addFact(user, product, BrandFact.pendingDraft(fact.content(), evidence(fact),
					BrandFact.Source.document(document.name(), fact.locator(), fact.quote())), document.id());
		}
		int unread = text.totalPages() - pagesSent;
		documents.save(user, document.done(unread));
		return new Result(kept.size(), rejected, unread);
	}

	/** 작업이 끝내 실패했을 때 문서에 실패 문구를 남긴다 */
	public void failed(UserId user, UUID documentId, String reason) {
		documents.find(user, documentId).ifPresent(document -> documents.save(user, document.failed(reason)));
	}

	/** 근거 칸에는 어디서 확인했는지만 적는다. 인용은 출처(source.quote)에 따로 둔다 (근거 글의 숫자가 검수의 허용 숫자를 넓히지 않게) */
	private static String evidence(DocumentFacts.Kept fact) {
		return "올린 문서에서 확인 (" + fact.locator() + ")";
	}

	private void stage(UserId user, ProductDocument document, ProductDocument.Stage stage, Consumer<ProductDocument.Stage> progress) {
		documents.save(user, document.running(stage));
		progress.accept(stage);
	}
}
