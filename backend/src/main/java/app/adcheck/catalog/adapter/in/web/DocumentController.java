package app.adcheck.catalog.adapter.in.web;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartFile;

import app.adcheck.catalog.application.ManageDocuments;
import app.adcheck.catalog.domain.ProductDocument;
import app.adcheck.shared.domain.JobStatus;
import app.adcheck.shared.domain.UserId;

/** 자료 문서 올리기·목록·삭제 (docs/store-flow.md 3장·6장). 남의 제품·문서는 404다. */
@RestController
public class DocumentController {

	private final ManageDocuments documents;

	public DocumentController(ManageDocuments documents) {
		this.documents = documents;
	}

	public record DocumentCreated(UUID id) {
	}

	/**
	 * @param stage       진행 단계 글 (읽는 중에만 있다)
	 * @param factCount   이 문서에서 온 사실 수 (확정 대기·확정·이전 값 모두)
	 * @param productCount 이 문서의 사실이 들어간 제품 수 (브랜드에 한꺼번에 올린 문서에서 쓴다)
	 * @param unreadPages 못 읽은 쪽 수 (글이 없는 쪽, 분량 한도를 넘은 쪽)
	 * @param error       실패 문구 (실패했을 때만 있다)
	 */
	public record Document(UUID id, String name, JobStatus status, String stage, int factCount, int productCount, int unreadPages,
			String error, Instant createdAt) {
		static Document of(ProductDocument d) {
			return new Document(d.id(), d.name(), d.status(), d.stage() == null ? null : d.stage().label(), d.factCount(),
					d.productCount(), d.unreadPages(), d.error(), d.createdAt());
		}
	}

	/** 문서를 올리면 바로 번호를 주고, 사실 뽑기는 작업이 한다. PDF·DOCX·PPTX·XLSX·TXT·MD, 30MB까지 (넘으면 413) */
	@PostMapping(path = "/api/products/{id}/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@ResponseStatus(HttpStatus.ACCEPTED)
	DocumentCreated upload(UserId user, @PathVariable UUID id, @RequestParam MultipartFile file) {
		if (file.getSize() > ProductDocument.MAX_BYTES) throw new MaxUploadSizeExceededException(ProductDocument.MAX_BYTES);
		return new DocumentCreated(documents.upload(user, id, file.getOriginalFilename(), file.getContentType(), file.getSize(),
				() -> Uploads.allBytes(file)));
	}

	/**
	 * 자료 한꺼번에 넣기: 제품을 정하지 않고 브랜드에 올린다. 읽을 때 사실을 제품별로 나누고, 없는 제품은 새로 만든다.
	 * 형식·크기 조건은 제품 문서와 같다
	 */
	@PostMapping(path = "/api/brands/{brandId}/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@ResponseStatus(HttpStatus.ACCEPTED)
	DocumentCreated uploadToBrand(UserId user, @PathVariable UUID brandId, @RequestParam MultipartFile file) {
		if (file.getSize() > ProductDocument.MAX_BYTES) throw new MaxUploadSizeExceededException(ProductDocument.MAX_BYTES);
		return new DocumentCreated(documents.uploadToBrand(user, brandId, file.getOriginalFilename(), file.getContentType(), file.getSize(),
				() -> Uploads.allBytes(file)));
	}

	/** 브랜드에 한꺼번에 올린 문서 목록 (제품 문서는 빠진다) */
	@GetMapping("/api/brands/{brandId}/documents")
	List<Document> listForBrand(UserId user, @PathVariable UUID brandId) {
		return documents.listForBrand(user, brandId).stream().map(Document::of).toList();
	}

	@GetMapping("/api/products/{id}/documents")
	List<Document> list(UserId user, @PathVariable UUID id) {
		return documents.list(user, id).stream().map(Document::of).toList();
	}

	/** 문서와 그 문서에서 온 사실을 함께 지운다 */
	@DeleteMapping("/api/documents/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void delete(UserId user, @PathVariable UUID id) {
		documents.delete(user, id);
	}
}
