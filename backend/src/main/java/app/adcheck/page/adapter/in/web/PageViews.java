package app.adcheck.page.adapter.in.web;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import app.adcheck.page.domain.BlockType;
import app.adcheck.page.domain.PageCategory;
import app.adcheck.page.domain.PageKind;
import app.adcheck.page.domain.Rule;
import app.adcheck.page.domain.SectionKind;
import app.adcheck.page.domain.Severity;
import app.adcheck.page.domain.StockPhoto;
import app.adcheck.shared.domain.JobStatus;

/** 글 API의 응답 모양 (docs/page-module.md 5장). 화면과의 약속이라 칸 이름을 바꾸지 않는다. */
public final class PageViews {

	private PageViews() {
	}

	/** 만들기·다시 만들기의 응답 */
	public record PageCreated(UUID id) {
	}

	/** @param passed 다 만들었고 검수에 걸린 곳이 없는지 */
	public record PageSummary(UUID id, PageKind kind, JobStatus status, String title, boolean passed, Instant createdAt) {
	}

	/**
	 * @param stage  진행 단계 글 (만드는 중에만 있다)
	 * @param images 상세페이지 이미지 주소 (순서대로). 블로그는 빈 목록
	 * @param error  실패 문구 (실패했을 때만 있다)
	 * @param photos   구역에 붙일 수 있는 제품 사진 (제품 사진 순서대로)
	 * @param category 상세페이지의 업종별 구성 (업종 없이 만든 예전 글은 일반). 블로그는 없다
	 * @param categoryLabel 업종별 구성의 화면 이름 ("의류"). 블로그는 없다
	 */
	public record PageView(UUID id, UUID productId, PageKind kind, String locale, JobStatus status, String stage, String title,
			List<PageSection> sections, PageReportView report, List<PageDropped> dropped, List<PageFact> facts,
			List<String> images, String error, List<PagePhoto> photos, PageCategory category, String categoryLabel) {
	}

	/**
	 * @param label   구역 종류의 화면 이름 ("첫 화면")
	 * @param photoId 붙인 제품 사진 (없을 수 있다). 사진 바꾸기에서 지금 사진을 알려 준다
	 */
	public record PageSection(SectionKind kind, String label, String heading, String photoUrl, UUID photoId, StockPhoto stockPhoto, List<PageBlock> blocks) {
	}

	/**
	 * 상세페이지의 업종별 구성 하나 (만들기 화면의 선택지).
	 *
	 * @param label 화면 이름 ("의류")
	 * @param hint  선택지 아래 한 줄 설명 (들어가는 구역)
	 */
	public record PageCategoryView(PageCategory kind, String label, String hint) {
	}

	/** 구역에 붙일 수 있는 제품 사진 */
	public record PagePhoto(UUID id, String url) {
	}

	/** @param text 표 줄(SPEC_ROW)은 "이름|값" */
	public record PageBlock(BlockType type, String text, List<String> factIds) {
	}

	public record PageReportView(boolean passed, List<PageFinding> findings) {
	}

	/**
	 * @param sectionIndex 구역 순번(0부터). 제목·글 전체면 -1
	 * @param blockIndex   블록 순번(0부터). 구역 제목·구역 전체면 -1
	 */
	public record PageFinding(Rule rule, Severity severity, int sectionIndex, int blockIndex, String found, String suggest,
			String message) {
	}

	public record PageDropped(String text, String reason) {
	}

	public record PageFact(String code, String content, String evidence) {
	}

	public record PageExported(String format, String content) {
	}

	/** 받은 글 검수 결과 (docs/store-flow.md 6장의 TextReview). @param passed FAIL이 하나도 없는지 */
	public record TextReviewView(boolean passed, List<TextFinding> findings) {
	}

	/**
	 * @param sentence 걸린 문장. 글 전체에 대한 지적(광고 표시 없음 등)이면 null
	 * @param found    틀린 낱말 (없을 수 있다)
	 * @param suggest  바꿀 값 (답이 하나일 때만)
	 */
	public record TextFinding(Rule rule, Severity severity, String sentence, String found, String suggest, String message) {
	}
}
