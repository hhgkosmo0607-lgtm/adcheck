package app.adcheck.catalog.application;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

import app.adcheck.catalog.application.port.BrandStore;
import app.adcheck.catalog.application.port.DocumentFiles;
import app.adcheck.catalog.application.port.DocumentStore;
import app.adcheck.catalog.application.port.ProductStore;
import app.adcheck.catalog.domain.Product;
import app.adcheck.catalog.domain.ProductDocument;
import app.adcheck.shared.application.port.IdGenerator;
import app.adcheck.shared.application.port.JobScheduler;
import app.adcheck.shared.application.port.UnitOfWork;
import app.adcheck.shared.domain.JobKind;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.error.NotFoundException;

/**
 * 자료 문서 올리기·목록·삭제. 사실 뽑기는 작업 대기열(JobKind.DOCUMENT)이 맡는다.
 * 제품 하나에 올리거나, 브랜드에 한꺼번에 올린다 (브랜드 문서는 읽을 때 사실을 제품별로 나눈다).
 */
public class ManageDocuments {

	/** 작업 payload에서 문서 번호를 담는 칸 이름 */
	public static final String DOCUMENT_ID = "documentId";
	private static final String SCOPE = "documents";

	private final BrandStore brands;
	private final ProductStore products;
	private final DocumentStore documents;
	private final DocumentFiles files;
	private final JobScheduler scheduler;
	private final UnitOfWork work;
	private final IdGenerator ids;

	public ManageDocuments(BrandStore brands, ProductStore products, DocumentStore documents, DocumentFiles files, JobScheduler scheduler,
			UnitOfWork work, IdGenerator ids) {
		this.brands = brands;
		this.products = products;
		this.documents = documents;
		this.files = files;
		this.scheduler = scheduler;
		this.work = work;
		this.ids = ids;
	}

	/**
	 * 원본을 저장하고 사실 뽑기 작업을 등록한다. 남의 제품은 404, 받지 않는 형식·빈 파일·30MB 초과는 400.
	 *
	 * @param bytes 형식·크기 확인을 통과한 뒤에만 읽는다
	 * @return 새 문서 번호
	 */
	public UUID upload(UserId user, UUID productId, String fileName, String contentType, long size, Supplier<byte[]> bytes) {
		Product product = products.find(user, productId).orElseThrow(() -> new NotFoundException("제품"));
		String name = ProductDocument.requireAcceptable(fileName, size);
		UUID id = ids.next();
		String path = DocumentFiles.path(user, productId, id, ProductDocument.extension(name));
		return store(user, ProductDocument.uploaded(id, product.brandId(), productId, name, path, contentType), bytes);
	}

	/**
	 * 브랜드에 한꺼번에 올리기: 제품을 정하지 않는다. 읽을 때 사실마다 제품을 정하고, 없는 제품은 새로 만든다.
	 * 남의 브랜드는 404, 받지 않는 형식·빈 파일·30MB 초과는 400.
	 */
	public UUID uploadToBrand(UserId user, UUID brandId, String fileName, String contentType, long size, Supplier<byte[]> bytes) {
		brands.find(user, brandId).orElseThrow(() -> new NotFoundException("브랜드"));
		String name = ProductDocument.requireAcceptable(fileName, size);
		UUID id = ids.next();
		String path = DocumentFiles.brandPath(user, brandId, id, ProductDocument.extension(name));
		return store(user, ProductDocument.uploaded(id, brandId, null, name, path, contentType), bytes);
	}

	/** 브랜드에 한꺼번에 올린 문서 목록, 최신순. 남의 브랜드면 404 */
	public List<ProductDocument> listForBrand(UserId user, UUID brandId) {
		brands.find(user, brandId).orElseThrow(() -> new NotFoundException("브랜드"));
		return documents.listForBrand(user, brandId);
	}

	private UUID store(UserId user, ProductDocument document, Supplier<byte[]> bytes) {
		String path = document.storagePath();
		UUID id = document.id();
		files.put(path, bytes.get(), document.contentType());
		try {
			return work.locked(user, SCOPE, () -> {
				documents.insert(user, document);
				scheduler.enqueue(user, null, JobKind.DOCUMENT, Map.of(DOCUMENT_ID, id.toString()));
				return id;
			});
		} catch (RuntimeException e) {
			// DB 저장이 실패하면 방금 올린 원본을 남기지 않는다
			files.delete(path);
			throw e;
		}
	}

	/** 제품의 문서 목록, 최신순. 남의 제품이면 404 */
	public List<ProductDocument> list(UserId user, UUID productId) {
		products.find(user, productId).orElseThrow(() -> new NotFoundException("제품"));
		return documents.list(user, productId);
	}

	/** 문서와 그 문서에서 온 사실(확정한 것 포함)을 지우고, 원본 파일도 지운다 */
	public void delete(UserId user, UUID id) {
		ProductDocument document = documents.find(user, id).orElseThrow(() -> new NotFoundException("문서"));
		if (!documents.delete(user, id)) throw new NotFoundException("문서");
		files.delete(document.storagePath());
	}
}
