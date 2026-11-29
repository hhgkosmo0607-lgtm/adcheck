package app.adcheck.catalog.application.port;

import java.util.List;

import app.adcheck.catalog.domain.DocumentFacts;

/** 문서 파일에서 쪽별 글을 뽑는다 (PDF·DOCX·PPTX·XLSX·TXT·MD). 사진 파일과 글이 없는 PDF 쪽(스캔)은 이미지로 돌려준다. */
public interface DocumentReader {

	/**
	 * 글을 읽은 결과.
	 *
	 * @param scans      글자를 AI로 읽어야 하는 쪽의 이미지 (사진 파일, 스캔한 PDF 쪽). 문서 순서대로
	 * @param totalPages 문서의 전체 쪽 수 (글이 없는 쪽 포함)
	 */
	record Text(List<DocumentFacts.Page> pages, List<Scan> scans, int totalPages) {
		public Text {
			pages = List.copyOf(pages);
			scans = List.copyOf(scans);
		}

		public Text(List<DocumentFacts.Page> pages, int totalPages) {
			this(pages, List.of(), totalPages);
		}
	}

	/** 이미지로 된 쪽. @param locator "3쪽", "사진" */
	record Scan(String locator, byte[] image, String contentType) {
	}

	/**
	 * @return 글이 있는 쪽과 이미지로 된 쪽, 문서 순서대로
	 * @throws Unreadable 깨진 파일·암호 걸린 파일·글도 이미지도 없는 파일
	 */
	Text read(String fileName, byte[] bytes);

	/** 다시 해도 읽을 수 없는 문서. 문구는 화면에 그대로 보여 준다 (파일 내용은 담지 않는다) */
	class Unreadable extends RuntimeException {
		public Unreadable(String message) {
			super(message);
		}
	}
}
