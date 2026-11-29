package app.adcheck.catalog.application.port;

import java.util.List;

import app.adcheck.catalog.domain.DocumentFacts;

/** 문서 파일에서 쪽별 글을 뽑는다 (PDF·DOCX·PPTX·XLSX·TXT·MD). */
public interface DocumentReader {

	/** 글을 읽은 결과. @param totalPages 문서의 전체 쪽 수 (글이 없는 쪽 포함) */
	record Text(List<DocumentFacts.Page> pages, int totalPages) {
		public Text {
			pages = List.copyOf(pages);
		}
	}

	/**
	 * @return 글이 있는 쪽만, 문서 순서대로
	 * @throws Unreadable 깨진 파일·암호 걸린 파일·글이 하나도 없는 파일 (스캔 문서)
	 */
	Text read(String fileName, byte[] bytes);

	/** 다시 해도 읽을 수 없는 문서. 문구는 화면에 그대로 보여 준다 (파일 내용은 담지 않는다) */
	class Unreadable extends RuntimeException {
		public Unreadable(String message) {
			super(message);
		}
	}
}
