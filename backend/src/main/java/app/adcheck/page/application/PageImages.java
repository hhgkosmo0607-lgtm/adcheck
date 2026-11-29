package app.adcheck.page.application;

import java.util.HashMap;
import java.util.List;
import java.util.UUID;

import app.adcheck.catalog.application.api.ProductSheet;
import app.adcheck.page.application.port.PageFiles;
import app.adcheck.page.application.port.PagePainter;
import app.adcheck.page.domain.PageDraft;
import app.adcheck.page.domain.PageKind;
import app.adcheck.shared.domain.UserId;

/** 상세페이지를 그려 저장한다. 블로그 글은 이미지가 없다. */
public class PageImages {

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
		return files.replace(user, pageId, jpegs);
	}
}
