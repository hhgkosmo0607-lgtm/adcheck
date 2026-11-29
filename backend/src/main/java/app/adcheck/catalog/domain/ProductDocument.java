package app.adcheck.catalog.domain;

import java.time.Instant;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import app.adcheck.shared.domain.JobStatus;
import app.adcheck.shared.domain.error.BadRequestException;

/**
 * 제품이나 브랜드에 올린 자료 문서 한 건과 사실 뽑기 상태.
 *
 * @param productId    문서를 올린 제품. 브랜드에 한꺼번에 올린 문서면 null (사실마다 제품을 AI가 나눈다)
 * @param factCount    이 문서에서 온 사실 수 (확정 대기·확정·이전 값 모두)
 * @param productCount 이 문서의 사실이 들어간 제품 수
 * @param unreadPages 못 읽은 쪽 수 (글이 없는 쪽, 분량 한도를 넘어 AI에 보내지 못한 쪽)
 * @param error       실패 문구. 실패했을 때만 있다
 */
public record ProductDocument(UUID id, UUID brandId, UUID productId, String name, String storagePath, String contentType,
		JobStatus status, Stage stage, int factCount, int productCount, int unreadPages, String error, Instant createdAt) {

	/** 받는 형식 */
	public static final Set<String> EXTENSIONS = Set.of("pdf", "docx", "pptx", "xlsx", "txt", "md", "jpg", "jpeg", "png", "webp");
	/** 사진 파일: 글자를 AI가 읽는다 */
	public static final Set<String> IMAGE_EXTENSIONS = Set.of("jpg", "jpeg", "png", "webp");
	public static final long MAX_BYTES = 30L * 1024 * 1024;
	static final int MAX_NAME = 120;

	/** 진행 단계. 화면에는 label을 보여 준다 */
	public enum Stage {
		READ("문서의 글을 읽고 있어요"),
		EXTRACT("문서에서 사실을 찾고 있어요");

		private final String label;

		Stage(String label) {
			this.label = label;
		}

		public String label() {
			return label;
		}
	}

	/** 방금 올린 문서 (대기). @param productId 브랜드에 한꺼번에 올렸으면 null */
	public static ProductDocument uploaded(UUID id, UUID brandId, UUID productId, String name, String storagePath, String contentType) {
		return new ProductDocument(id, brandId, productId, name, storagePath, contentType, JobStatus.QUEUED, null, 0, 0, 0, null, null);
	}

	/** 브랜드에 한꺼번에 올린 문서인가 (사실을 제품별로 나눠 넣는다) */
	public boolean forBrand() {
		return productId == null;
	}

	/** 올릴 수 있는 파일인지 본다. 형식·크기가 맞지 않으면 400 */
	public static String requireAcceptable(String fileName, long size) {
		String name = cleanName(fileName);
		if (!EXTENSIONS.contains(extension(name))) throw new BadRequestException("PDF, DOCX, PPTX, XLSX, TXT, MD 파일이나 사진(JPG, PNG, WEBP)만 올릴 수 있어요");
		if (size <= 0) throw new BadRequestException("빈 파일이에요. 내용이 있는 파일을 올려 주세요");
		if (size > MAX_BYTES) throw new BadRequestException("문서가 너무 커요. 30MB까지 올릴 수 있어요");
		return name;
	}

	/** 소문자 확장자. 없으면 빈 글 */
	public static String extension(String fileName) {
		int dot = fileName == null ? -1 : fileName.lastIndexOf('.');
		return dot < 0 ? "" : fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
	}

	/** 경로를 떼고 길이를 줄인 파일 이름 */
	static String cleanName(String fileName) {
		String name = fileName == null ? "" : fileName.replace('\\', '/');
		name = name.substring(name.lastIndexOf('/') + 1).strip();
		if (name.length() > MAX_NAME) name = name.substring(name.length() - MAX_NAME);
		return name;
	}

	public ProductDocument running(Stage stage) {
		return new ProductDocument(id, brandId, productId, name, storagePath, contentType, JobStatus.RUNNING, stage, factCount, productCount, unreadPages, null, createdAt);
	}

	public ProductDocument done(int unreadPages) {
		return new ProductDocument(id, brandId, productId, name, storagePath, contentType, JobStatus.DONE, null, factCount, productCount, unreadPages, null, createdAt);
	}

	public ProductDocument failed(String error) {
		return new ProductDocument(id, brandId, productId, name, storagePath, contentType, JobStatus.FAILED, null, factCount, productCount, unreadPages, error, createdAt);
	}
}
