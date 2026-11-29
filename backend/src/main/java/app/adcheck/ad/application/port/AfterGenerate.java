package app.adcheck.ad.application.port;

import java.util.UUID;

import app.adcheck.shared.domain.UserId;

/** 광고 완성 직후 자동 게시를 걸고, 걸었으면 true를 돌려준다. */
public interface AfterGenerate {

	boolean afterGenerate(UserId user, UUID brandId, UUID contentId);
}
