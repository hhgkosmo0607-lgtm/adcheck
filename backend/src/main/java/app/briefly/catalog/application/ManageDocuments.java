package app.briefly.catalog.application;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

import app.briefly.catalog.application.port.DocumentFiles;
import app.briefly.catalog.application.port.DocumentStore;
import app.briefly.catalog.application.port.ProductStore;
import app.briefly.catalog.domain.Product;
import app.briefly.catalog.domain.ProductDocument;
import app.briefly.shared.application.port.IdGenerator;
import app.briefly.shared.application.port.JobScheduler;
import app.briefly.shared.application.port.UnitOfWork;
import app.briefly.shared.domain.JobKind;
import app.briefly.shared.domain.UserId;
import app.briefly.shared.domain.error.NotFoundException;

/** 자료 문서 올리기·목록·삭제. 사실 뽑기는 작업 대기열(JobKind.DOCUMENT)이 맡는다. */
public class ManageDocuments {

	/** 작업 payload에서 문서 번호를 담는 칸 이름 */
	public static final String DOCUMENT_ID = "documentId";
	private static final String SCOPE = "documents";

	private final ProductStore products;
	private final DocumentStore documents;
	private final DocumentFiles files;
	private final JobScheduler scheduler;
	private final UnitOfWork work;
	private final IdGenerator ids;

	public ManageDocuments(ProductStore products, DocumentStore documents, DocumentFiles files, JobScheduler scheduler, UnitOfWork work,
			IdGenerator ids) {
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
		files.put(path, bytes.get(), contentType);
		try {
			return work.locked(user, SCOPE, () -> {
				documents.insert(user, ProductDocument.uploaded(id, product.brandId(), productId, name, path, contentType));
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
