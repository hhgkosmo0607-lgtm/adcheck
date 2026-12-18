package app.adcheck.catalog.application;

import app.adcheck.ad.application.port.PhotoFocusFinder;
import app.adcheck.ad.domain.context.AdPhoto;
import app.adcheck.catalog.application.port.BrandStore;
import app.adcheck.catalog.domain.Asset;
import app.adcheck.shared.domain.PhotoFocus;
import app.adcheck.shared.domain.UserId;

/**
 * 렌더링 직전에 남은 분석을 기다린다. 완료·실패·사용자 지정 사진은 다시 분석하지 않는다.
 * 다른 서버가 분석 중이면 정해진 시간까지 기다린다. 그래도 끝나지 않으면 초점 없이(가운데 기준으로) 그린다:
 * 광고 작업은 시작할 때 사진 분석이 끝나기를 기다리므로(끝나지 않으면 미룬다) 여기까지 남는 경우는 드물다.
 */
public class PhotoFocusFiller implements PhotoFocusFinder {
    private final PhotoAnalysis analysis;
    private final BrandStore brands;

    public PhotoFocusFiller(PhotoAnalysis analysis, BrandStore brands) {
        this.analysis = analysis;
        this.brands = brands;
    }

    @Override
    public PhotoFocus find(UserId user, AdPhoto photo, byte[] bytes) {
        if (photo.focus() != null) return photo.focus();
        if (photo.kind() == AdPhoto.Kind.LOGO || bytes == null) return null;
        analysis.await(user, photo.id());
        return brands.asset(user, photo.id()).map(Asset::focus).orElse(null);
    }
}
