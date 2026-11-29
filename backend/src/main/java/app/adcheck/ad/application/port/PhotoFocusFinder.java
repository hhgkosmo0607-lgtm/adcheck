package app.adcheck.ad.application.port;

import app.adcheck.ad.domain.context.AdPhoto;
import app.adcheck.shared.domain.PhotoFocus;
import app.adcheck.shared.domain.UserId;

/** 제품 위치를 모르는 예전 사진의 제품(주 피사체) 위치를 찾아 저장한다. 그릴 때 사진마다 한 번만 부른다. */
public interface PhotoFocusFinder {
	/** @return 찾은 위치. 못 찾으면 null (그러면 칸 가운데로 자른다) */
	PhotoFocus find(UserId user, AdPhoto photo, byte[] bytes);
}
