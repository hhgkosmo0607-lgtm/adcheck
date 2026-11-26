package app.briefly.page.domain;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import app.briefly.shared.domain.JobStatus;

/**
 * 블로그 글·상세페이지 한 편과 그 제작 상태.
 *
 * @param images 상세페이지 이미지의 저장 경로 (순서대로). 블로그는 빈 목록
 * @param error  실패 문구. 실패했을 때만 있다
 */
public record Page(UUID id, UUID brandId, UUID productId, PageKind kind, String locale, JobStatus status, PageStage stage,
		PageOptions options, PageDraft draft, PageReport report, List<Dropped> dropped, List<String> images, String error,
		Instant createdAt) {

	public static final String KOREAN = "ko";

	public Page {
		locale = locale == null ? KOREAN : locale;
		options = options == null ? new PageOptions(true, null, null) : options;
		draft = draft == null ? PageDraft.EMPTY : draft;
		report = report == null ? PageReport.NONE : report;
		dropped = dropped == null ? List.of() : List.copyOf(dropped);
		images = images == null ? List.of() : List.copyOf(images);
	}

	/** 새로 요청한 글 (대기) */
	public static Page requested(UUID id, UUID brandId, UUID productId, PageKind kind, PageOptions options) {
		return new Page(id, brandId, productId, kind, KOREAN, JobStatus.QUEUED, null, options, null, null, null, null, null, null);
	}

	public String title() {
		return draft.title();
	}

	public boolean done() {
		return status == JobStatus.DONE;
	}

	public boolean failed() {
		return status == JobStatus.FAILED;
	}

	/** 내보낼 수 있는지: 다 만들었고 검수에 걸린 곳이 없다 */
	public boolean exportable() {
		return done() && report.passed();
	}

	public Page queued() {
		return new Page(id, brandId, productId, kind, locale, JobStatus.QUEUED, null, options, draft, report, dropped, images, null, createdAt);
	}

	public Page running(PageStage stage) {
		return new Page(id, brandId, productId, kind, locale, JobStatus.RUNNING, stage, options, draft, report, dropped, images, null, createdAt);
	}

	public Page finished(PageDraft draft, PageReport report, List<Dropped> dropped, List<String> images) {
		return new Page(id, brandId, productId, kind, locale, JobStatus.DONE, null, options, draft, report, dropped, images, null, createdAt);
	}

	public Page failed(String error) {
		return new Page(id, brandId, productId, kind, locale, JobStatus.FAILED, null, options, draft, report, dropped, images, error, createdAt);
	}

	/** 다 만든 글을 고친 사본 (상태는 그대로 완료) */
	public Page edited(PageDraft draft, PageReport report, List<String> images) {
		return finished(draft, report, dropped, images);
	}
}
