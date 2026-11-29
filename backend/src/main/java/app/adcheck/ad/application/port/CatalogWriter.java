package app.adcheck.ad.application.port;

import java.util.UUID;

import app.adcheck.ad.domain.look.Look;
import app.adcheck.shared.domain.UserId;

/** 광고를 만들 때 고른 값과 되묻기로 받은 근거를 기억한다. */
public interface CatalogWriter {

	void setTarget(UserId user, UUID productId, String target);

	void setGenre(UserId user, UUID productId, String genre);

	void touch(UserId user, UUID productId);

	void touchBrand(UserId user, UUID brandId);

	boolean setFactEvidence(UserId user, UUID productId, String code, String evidence);

	void rememberLook(UserId user, UUID brandId, String tone, Look look);
}
