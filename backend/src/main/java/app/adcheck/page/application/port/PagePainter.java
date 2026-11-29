package app.adcheck.page.application.port;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import app.adcheck.page.domain.PageDraft;

/** 상세페이지를 폭 860px 이미지 여러 장으로 그린다. */
public interface PagePainter {

	/** @return 위에서부터 차례로 자른 JPEG */
	List<byte[]> paint(Sheet sheet);

	/**
	 * @param color  브랜드 대표색 (#rrggbb). 없으면 중립색으로 그린다
	 * @param photos 구역에 붙인 사진 (사진 ID → 파일)
	 */
	record Sheet(PageDraft draft, String brand, String color, Map<UUID, Photo> photos) {
		public Sheet {
			photos = Map.copyOf(photos);
		}
	}

	record Photo(byte[] bytes, String contentType) {
	}
}
