package app.adcheck.publishing.application;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import app.adcheck.ad.application.api.PublishableAds;
import app.adcheck.ad.application.port.AfterGenerate;
import app.adcheck.ad.domain.write.ReviewRound;
import app.adcheck.publishing.application.port.IgAccountStore;
import app.adcheck.shared.domain.UserId;

/**
	* 자동 게시 (간편 모드). 사용자가 켠 계정에만, 안전할 때만 올린다:
	* 마지막 법규 검수 통과 + 확인할 '일반 지식' 문장 없음 + 코드가 고친 "확인이 필요한 곳" 없음 + 연결이 살아 있음.
	* 하나라도 아니면 올리지 않고 결과 화면에서 사용자가 직접 올린다. 실패해도 제작은 성공으로 둔다.
	*/
public class AutoPublisher implements AfterGenerate {

	private static final Logger log = LoggerFactory.getLogger(AutoPublisher.class);

	private final IgAccountStore accounts;
	private final PublishableAds contents;
	private final PublishService publish;

	public AutoPublisher(IgAccountStore accounts, PublishableAds contents, PublishService publish) {
		this.accounts = accounts;
		this.contents = contents;
		this.publish = publish;
	}

	/** @return 게시를 걸었으면 true */
	@Override
	public boolean afterGenerate(UserId user, UUID brandId, UUID contentId) {
		var acc = accounts.forBrand(user, brandId).orElse(null);
		if (acc == null || !acc.autoPublish() || !acc.canPublish(OffsetDateTime.now())) return false;
		var content = contents.find(user, contentId).orElse(null);
		if (content == null || !content.knowledgeConfirmed() || content.needsCheck()) return false;
		if (!passed(contents.reviews(user, contentId))) return false;
		try {
			publish.autoPublish(user, contentId, acc.id());
			accounts.event(user, acc.id(), "AUTO_PUBLISH", "content " + contentId);
			return true;
		} catch (RuntimeException e) {
			log.warn("자동 게시를 걸지 못했습니다 content={}: {}", contentId, e.getMessage());
			return false;
		}
	}

	static boolean passed(List<ReviewRound> reviews) {
		return !reviews.isEmpty() && reviews.getLast().passed();
	}
}
