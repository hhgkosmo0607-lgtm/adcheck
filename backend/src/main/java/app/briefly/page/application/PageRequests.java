package app.briefly.page.application;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import app.briefly.ad.application.port.CatalogReader;
import app.briefly.page.application.port.PageFiles;
import app.briefly.page.application.port.PageStore;
import app.briefly.page.domain.Page;
import app.briefly.page.domain.PageKind;
import app.briefly.page.domain.PageOptions;
import app.briefly.shared.application.port.DeletedFiles;
import app.briefly.shared.application.port.IdGenerator;
import app.briefly.shared.application.port.JobScheduler;
import app.briefly.shared.application.port.UnitOfWork;
import app.briefly.shared.domain.JobKind;
import app.briefly.shared.domain.UserId;
import app.briefly.shared.domain.error.BadRequestException;
import app.briefly.shared.domain.error.ConflictException;
import app.briefly.shared.domain.error.NotFoundException;

/** 글 만들기 요청·다시 만들기·지우기. 제작은 작업 대기열이 맡는다. */
public class PageRequests {

	/** 작업 payload에서 글 번호를 담는 칸 이름 */
	public static final String PAGE_ID = "pageId";
	private static final String SCOPE = "pages";

	private final PageStore store;
	private final CatalogReader catalog;
	private final JobScheduler scheduler;
	private final UnitOfWork work;
	private final IdGenerator ids;
	private final DeletedFiles files;

	public PageRequests(PageStore store, CatalogReader catalog, JobScheduler scheduler, UnitOfWork work, IdGenerator ids,
			DeletedFiles files) {
		this.store = store;
		this.catalog = catalog;
		this.scheduler = scheduler;
		this.work = work;
		this.ids = ids;
		this.files = files;
	}

	/** @return 새 글 번호. 제작은 뒤에서 이어진다 */
	public UUID create(UserId user, UUID productId, PageKind kind, PageOptions options) {
		if (kind == null) throw new BadRequestException("블로그 글과 상세페이지 중 무엇을 만들지 골라주세요");
		// 남의 제품·없는 제품이면 여기서 404
		var ctx = catalog.context(user, productId);
		if (ctx.facts().isEmpty()) throw new BadRequestException("제품의 장점을 하나 이상 등록한 뒤 만들어주세요");
		// 글에는 확정된 사실만 들어간다. 확정 대기·이전 값·없는 번호를 골랐으면 거절한다
		var unknown = options.factCodes().stream().filter(code -> ctx.fact(code).isEmpty()).toList();
		if (!unknown.isEmpty()) throw new BadRequestException("확정된 사실만 고를 수 있어요: " + String.join(", ", unknown));
		if (options.notices().size() > PageOptions.MAX_NOTICES)
			throw new BadRequestException("필수 고지는 " + PageOptions.MAX_NOTICES + "개까지 넣을 수 있어요");
		if (options.notices().stream().anyMatch(n -> n.length() > PageOptions.MAX_NOTICE_LENGTH))
			throw new BadRequestException("필수 고지 한 줄은 " + PageOptions.MAX_NOTICE_LENGTH + "자까지 적을 수 있어요");
		Page page = Page.requested(ids.next(), ctx.brand().id(), productId, kind, options);
		return work.locked(user, SCOPE, () -> {
			store.insert(user, page);
			enqueue(user, page.id());
			return page.id();
		});
	}

	/** 실패한 글을 다시 만든다 */
	public UUID retry(UserId user, UUID id) {
		return work.locked(user, SCOPE, () -> {
			Page page = store.find(user, id).orElseThrow(() -> new NotFoundException("글"));
			if (!page.failed()) throw new ConflictException("실패한 글만 다시 만들 수 있어요");
			store.save(user, page.queued());
			enqueue(user, id);
			return id;
		});
	}

	public void delete(UserId user, UUID id) {
		if (!store.delete(user, id)) throw new NotFoundException("글");
		files.delete(List.of(PageFiles.folder(user, id)));
	}

	private void enqueue(UserId user, UUID pageId) {
		scheduler.enqueue(user, null, JobKind.PAGE, Map.of(PAGE_ID, pageId.toString()));
	}
}
