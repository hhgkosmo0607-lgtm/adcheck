package app.adcheck.catalog.application;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

import app.adcheck.catalog.application.port.DocumentFactAi;
import app.adcheck.catalog.application.port.DocumentFiles;
import app.adcheck.catalog.application.port.DocumentReader;
import app.adcheck.catalog.application.port.BrandStore;
import app.adcheck.catalog.application.port.DocumentStore;
import app.adcheck.catalog.application.port.ImageTextAi;
import app.adcheck.catalog.application.port.ProductStore;
import app.adcheck.catalog.domain.Brand;
import app.adcheck.catalog.domain.BrandFact;
import app.adcheck.catalog.domain.DocumentFacts;
import app.adcheck.catalog.domain.Product;
import app.adcheck.catalog.domain.ProductDocument;
import app.adcheck.catalog.domain.ProductNames;
import app.adcheck.shared.application.port.AiUsageStore;
import app.adcheck.shared.application.port.UnitOfWork;
import app.adcheck.shared.domain.RetryableFailure;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.ai.AiUsageEntry.Outcome;
import app.adcheck.shared.domain.ai.LlmUsage;
import app.adcheck.shared.domain.ai.UsageCarrying;
import app.adcheck.shared.domain.number.KoreanNumbers;

/**
 * 문서 한 건에서 사실 뽑기: 쪽별 글 뽑기 → 12,000자씩 최대 5묶음을 AI에 보내 후보 받기 → 인용·숫자 검증 → 확정 대기로 저장.
 * 브랜드에 한꺼번에 올린 문서는 AI가 사실마다 제품 이름을 붙이고, 코드가 그 이름을 브랜드의 제품과 맞춘다.
 * 맞는 제품이 없으면 새 제품을 만든다 (사실이 하나라도 남은 이름만, 문서 하나에 최대 {@link #MAX_NEW_PRODUCTS}개).
 * 가격 칸이 빈 제품은 그 제품의 가격 사실에 적힌 금액으로 채운다.
 * 같은 문서로 다시 불려도 이미 있는 내용은 다시 넣지 않는다.
 * 단계와 결과를 저장할 때마다 UnitOfWork에서 작업 표를 확인한다. 다른 서버가 회수해 갔으면 저장하지 않는다(JobLeaseLost).
 */
public class ReadDocument {

	/** 문서 하나가 새로 만들 수 있는 제품 수. 넘는 제품의 사실은 버린 것으로 센다 */
	static final int MAX_NEW_PRODUCTS = 30;

	private final DocumentStore documents;
	private final BrandStore brands;
	private final ProductStore products;
	private final DocumentFiles files;
	private final DocumentReader reader;
	private final DocumentFactAi ai;
	private final ImageTextAi images;
	private final AiUsageStore usage;
	private final UnitOfWork work;
	private final DocumentFacts rules = new DocumentFacts(new KoreanNumbers());

	public ReadDocument(DocumentStore documents, BrandStore brands, ProductStore products, DocumentFiles files, DocumentReader reader,
			DocumentFactAi ai, ImageTextAi images, AiUsageStore usage, UnitOfWork work) {
		this.work = work;
		this.documents = documents;
		this.brands = brands;
		this.products = products;
		this.files = files;
		this.reader = reader;
		this.images = images;
		this.ai = ai;
		this.usage = usage;
	}

	/**
	 * @param added       새로 넣은 확정 대기 사실 수
	 * @param rejected    검증에서 버린 후보 수 (인용이 원문에 없음, 숫자가 인용에 없음, 이미 있는 내용, 제품을 정하지 못함)
	 * @param unreadPages 못 읽은 쪽 수
	 * @param newProducts 새로 만든 제품 수 (브랜드 문서에서만)
	 */
	public record Result(int added, int rejected, int unreadPages, int newProducts) { }

	/**
	 * @return 뽑은 결과. 그 사이 문서나 제품이 지워졌으면 null
	 * @throws DocumentReader.Unreadable 읽을 수 없는 문서 (다시 해도 같다)
	 */
	public Result read(UserId user, UUID documentId, Consumer<ProductDocument.Stage> progress) {
		ProductDocument document = documents.find(user, documentId).orElse(null);
		if (document == null) return null;
		if (document.forBrand()) return readForBrand(user, document, progress);
		Product product = products.find(user, document.productId()).orElse(null);
		if (product == null) return null;

		stage(user, document, ProductDocument.Stage.READ, progress);
		var text = reader.read(document.name(), files.read(document.storagePath()));
		stage(user, document, ProductDocument.Stage.EXTRACT, progress);
		var usages = new ArrayList<LlmUsage>();
		var read = pages(user, document, text, product.id(), usages);
		var chunks = DocumentFacts.chunks(read.pages());
		var pageText = DocumentFacts.byLocator(read.pages());
		var seen = new HashSet<String>();
		products.facts(user, product.id()).forEach(f -> seen.add(DocumentFacts.squash(f.content())));
		var kept = new ArrayList<DocumentFacts.Kept>();
		int rejected = 0;
		int pagesSent = 0;
		for (var chunk : chunks.subList(0, Math.min(chunks.size(), DocumentFacts.MAX_CHUNKS))) {
			DocumentFactAi.Extracted extracted;
			try {
				extracted = ai.extract(product.name(), document.name(), chunk);
			} catch (RuntimeException e) {
				usages.addAll(UsageCarrying.of(e)); // 실패한 시도도 남긴다 (요금이 나갔을 수 있다)
				// 첫 묶음부터 실패하면 작업 대기열이 다시 시도한다. 뒤 묶음의 실패는 앞에서 받은 것까지만 쓰고 끝낸다
				if (pagesSent == 0 || !(e instanceof RetryableFailure)) {
					usage.record(user, null, null, product.id(), usages, Outcome.FAILED);
					throw e;
				}
				break;
			}
			usages.addAll(extracted.usages());
			pagesSent += chunk.size();
			for (var proposal : extracted.proposals()) {
				var judged = rules.judge(proposal, pageText, seen);
				if (judged.isPresent()) kept.add(judged.get());
				else rejected++;
			}
		}
		usage.record(user, null, null, product.id(), usages, Outcome.SUCCEEDED);
		int unread = text.totalPages() - pagesSent;
		int dropped = rejected;
		return work.locked(user, "document:" + documentId, () -> {
			// 저장하는 사이 문서가 지워졌으면 넣지 않는다
			if (documents.find(user, documentId).isEmpty()) return null;
			for (var fact : kept) {
				products.addFact(user, product, BrandFact.pendingDraft(fact.content(), evidence(fact, read.fromImages()),
						BrandFact.Source.document(document.name(), fact.locator(), fact.quote())), document.id());
			}
			documents.save(user, document.done(unread));
			return new Result(kept.size(), dropped, unread, 0);
		});
	}

	/** 브랜드 문서: 사실마다 제품을 정해 넣는다. 이름이 맞는 제품이 없으면 새로 만든다 */
	private Result readForBrand(UserId user, ProductDocument document, Consumer<ProductDocument.Stage> progress) {
		Brand brand = brands.find(user, document.brandId()).orElse(null);
		if (brand == null) return null;

		stage(user, document, ProductDocument.Stage.READ, progress);
		var text = reader.read(document.name(), files.read(document.storagePath()));
		stage(user, document, ProductDocument.Stage.EXTRACT, progress);
		var usages = new ArrayList<LlmUsage>();
		List<Product> existing = products.list(user, brand.id());
		List<String> names = existing.stream().map(Product::name).toList();
		var read = pages(user, document, text, null, usages);
		var chunks = DocumentFacts.chunks(read.pages());
		var pageText = DocumentFacts.byLocator(read.pages());
		// 제품 열쇠(기존 제품은 id, 새 제품은 이름 열쇠) → 이미 있는 내용 / 남긴 사실
		var seen = new HashMap<String, Set<String>>();
		var kept = new LinkedHashMap<String, List<DocumentFacts.Kept>>();
		var target = new HashMap<String, Product>();
		var newNames = new LinkedHashMap<String, String>();
		int rejected = 0;
		int pagesSent = 0;
		for (var chunk : chunks.subList(0, Math.min(chunks.size(), DocumentFacts.MAX_CHUNKS))) {
			DocumentFactAi.Sorted sorted;
			try {
				sorted = ai.sort(brand.name(), names, document.name(), chunk);
			} catch (RuntimeException e) {
				usages.addAll(UsageCarrying.of(e)); // 실패한 시도도 남긴다 (요금이 나갔을 수 있다)
				if (pagesSent == 0 || !(e instanceof RetryableFailure)) {
					usage.record(user, null, null, null, usages, Outcome.FAILED);
					throw e;
				}
				break;
			}
			usages.addAll(sorted.usages());
			pagesSent += chunk.size();
			for (var placed : sorted.proposals()) {
				String key = place(placed.product(), existing, target, newNames);
				if (key == null) {
					rejected++;
					continue;
				}
				var known = seen.computeIfAbsent(key, k -> {
					var set = new HashSet<String>();
					Product p = target.get(k);
					if (p != null) products.facts(user, p.id()).forEach(f -> set.add(DocumentFacts.squash(f.content())));
					return set;
				});
				var judged = rules.judge(placed.proposal(), pageText, known);
				if (judged.isPresent()) kept.computeIfAbsent(key, k -> new ArrayList<>()).add(judged.get());
				else rejected++;
			}
		}
		usage.record(user, null, null, null, usages, Outcome.SUCCEEDED);
		int unread = text.totalPages() - pagesSent;
		int sortedOut = rejected;
		// 다른 문서와 잠금 순서가 같도록 기존 제품은 ID순으로, 새 제품끼리는 문서에 나온 순서대로 처리한다
		var ordered = new ArrayList<>(kept.entrySet());
		ordered.sort(Comparator.comparing(e -> target.containsKey(e.getKey()) ? e.getKey() : "new"));
		return work.locked(user, "document:" + document.id(), () -> {
			if (documents.find(user, document.id()).isEmpty()) return null;
			int added = 0, created = 0;
			int dropped = sortedOut;
			for (var entry : ordered) {
				Product product = target.get(entry.getKey());
				if (product == null) {
					if (created >= MAX_NEW_PRODUCTS) {
						dropped += entry.getValue().size();
						continue;
					}
					UUID id = products.insert(user, brand.id(), newNames.get(entry.getKey()), null, null);
					product = products.find(user, id).orElseThrow();
					created++;
				}
				// 가격 칸이 빈 제품만 문서의 가격으로 채운다. 이미 있는 가격은 바꾸지 않는다 (다른 값은 확정 대기 사실로 비교한다)
				if (product.price() == null || product.price().isBlank()) {
					var price = DocumentFacts.price(entry.getValue());
					if (price.isPresent()) products.update(user, product.id(), product.name(), price.get(), product.salesUrl(), null);
				}
				for (var fact : entry.getValue()) {
					products.addFact(user, product, BrandFact.pendingDraft(fact.content(), evidence(fact, read.fromImages()),
							BrandFact.Source.document(document.name(), fact.locator(), fact.quote())), document.id());
					added++;
				}
			}
			documents.save(user, document.done(unread));
			return new Result(added, dropped, unread, created);
		});
	}

	/**
	 * AI가 붙인 제품 이름을 열쇠로 바꾼다. 기존 제품이면 그 제품 id, 아니면 새 제품 이름의 열쇠.
	 *
	 * @return 제품을 정하지 못했으면(빈 이름) null
	 */
	private static String place(String name, List<Product> existing, Map<String, Product> target, Map<String, String> newNames) {
		var match = ProductNames.match(name, existing);
		if (match.isPresent()) {
			String key = match.get().id().toString();
			target.put(key, match.get());
			return key;
		}
		var clean = ProductNames.clean(name);
		if (clean.isEmpty()) return null;
		String key = "new:" + ProductNames.key(clean.get());
		newNames.putIfAbsent(key, clean.get());
		return key;
	}

	/** 작업이 끝내 실패했을 때 문서에 실패 문구를 남긴다 */
	public void failed(UserId user, UUID documentId, String reason) {
		documents.find(user, documentId).ifPresent(document -> documents.save(user, document.failed(reason)));
	}

	/**
	 * 근거 칸에는 어디서 확인했는지만 적는다. 인용은 출처(source.quote)에 따로 둔다 (근거 글의 숫자가 검수의 허용 숫자를 넓히지 않게).
	 * 이미지에서 AI가 읽은 쪽이면 그렇다고 적는다 (읽기가 틀렸을 수 있으니 확정 전에 원본을 보게).
	 */
	private static String evidence(DocumentFacts.Kept fact, Set<String> fromImages) {
		return fromImages.contains(fact.locator()) ? "올린 이미지에서 읽음 (" + fact.locator() + ")" : "올린 문서에서 확인 (" + fact.locator() + ")";
	}

	/** @param fromImages 이미지에서 AI가 읽은 쪽의 위치 */
	private record Pages(List<DocumentFacts.Page> pages, Set<String> fromImages) {
	}

	/**
	 * 글이 있는 쪽에, 이미지로 된 쪽을 AI가 읽은 글을 더한다.
	 * 아직 읽은 글이 하나도 없을 때의 실패는 던져서 대기열이 다시 시도하게 하고, 그 뒤의 일시 실패는 읽은 데까지만 쓴다.
	 */
	private Pages pages(UserId user, ProductDocument document, DocumentReader.Text text, UUID productId, List<LlmUsage> usages) {
		var pages = new ArrayList<>(text.pages());
		var fromImages = new HashSet<String>();
		for (var scan : text.scans()) {
			ImageTextAi.Read read;
			try {
				read = images.read(document.name(), scan.locator(), scan.image(), scan.contentType());
			} catch (RuntimeException e) {
				usages.addAll(UsageCarrying.of(e)); // 실패한 시도도 남긴다 (요금이 나갔을 수 있다)
				if (pages.isEmpty() || !(e instanceof RetryableFailure)) {
					usage.record(user, null, null, productId, usages, Outcome.FAILED);
					throw e;
				}
				break;
			}
			usages.addAll(read.usages());
			if (read.text() != null && !read.text().isBlank()) {
				pages.add(new DocumentFacts.Page(scan.locator(), read.text().strip()));
				fromImages.add(scan.locator());
			}
		}
		return new Pages(pages, fromImages);
	}

	private void stage(UserId user, ProductDocument document, ProductDocument.Stage stage, Consumer<ProductDocument.Stage> progress) {
		work.locked(user, "document:" + document.id(), () -> {
			documents.save(user, document.running(stage));
			return null;
		});
		progress.accept(stage);
	}
}
