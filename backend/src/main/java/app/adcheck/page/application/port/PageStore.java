package app.adcheck.page.application.port;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import app.adcheck.page.domain.Page;
import app.adcheck.page.domain.PageReport;
import app.adcheck.shared.domain.UserId;

/** 글 저장소. 모든 조회·변경은 사용자 것만 본다. */
public interface PageStore {

	void insert(UserId user, Page page);

	Optional<Page> find(UserId user, UUID id);

	/** 제품의 글 목록, 최신순 */
	List<Page> list(UserId user, UUID productId);

	/** 상태·초안·검수 결과·뺀 글·이미지를 통째로 다시 쓴다 */
	/** @return 글이 아직 있어 저장했으면 true (그 사이 지워졌으면 false) */
	boolean save(UserId user, Page page);

	/** 내보내기 중 글이 바뀌지 않았을 때만 검수 결과를 갱신한다 */
	void saveReportIfUnchanged(UserId user, Page checked, PageReport report);

	/** @return 지웠으면 true */
	boolean delete(UserId user, UUID id);
}
