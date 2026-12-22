package app.adcheck.page.application;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import app.adcheck.catalog.application.api.ProductSheet;
import app.adcheck.page.application.port.PageFiles;
import app.adcheck.page.application.port.PagePainter;
import app.adcheck.page.domain.PageDraft;
import app.adcheck.page.domain.PageKind;
import app.adcheck.shared.domain.UserId;

/** 상세페이지를 그려 저장한다. 블로그는 구역 사진만 쓰고 완성 이미지를 그리지 않는다. */
public class PageImages {

	private static final Logger log = LoggerFactory.getLogger(PageImages.class);

	private final PagePainter painter;
	private final PageFiles files;

	public PageImages(PagePainter painter, PageFiles files) {
		this.painter = painter;
		this.files = files;
	}

	/** @return 저장한 이미지 경로 (순서대로). 그리지 않는 종류면 빈 목록 */
	public List<String> draw(UserId user, UUID pageId, PageKind kind, PageDraft draft, PageMaterials materials) {
		if (!kind.rendered()) return List.of();
		var photos = new HashMap<UUID, PagePainter.Photo>();
		for (ProductSheet.Photo photo : materials.context().photos()) {
			boolean used = draft.sections().stream().anyMatch(s -> photo.id().equals(s.photoId()));
			if (used) photos.put(photo.id(), new PagePainter.Photo(files.photo(photo.storagePath()), photo.contentType()));
		}
		var jpegs = painter.paint(new PagePainter.Sheet(draft, materials.context().brand().name(), materials.color(), photos));
		return files.write(user, pageId, jpegs);
	}

	/**
	 * 저장한 결과에 맞춰 이미지를 정리한다. 저장했으면 예전 이미지 중 안 쓰는 것을, 못 했으면 이번에 그린 것을 지운다.
	 * 지우기에 실패해도 글은 그대로다 (남은 파일은 글을 지울 때 폴더째 지운다)
	 */
	public void settle(List<String> before, List<String> drawn, boolean saved) {
		var gone = new ArrayList<>(saved ? before : drawn);
		gone.removeAll(saved ? drawn : before);
		try {
			files.delete(gone);
		} catch (RuntimeException e) {
			log.warn("상세페이지 이미지 정리 실패: {}", e.toString());
		}
	}
}
