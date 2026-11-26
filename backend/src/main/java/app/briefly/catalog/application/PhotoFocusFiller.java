package app.briefly.catalog.application;

import app.briefly.ad.application.port.PhotoFocusFinder;
import app.briefly.ad.domain.context.AdPhoto;
import app.briefly.catalog.application.port.BrandStore;
import app.briefly.catalog.domain.Asset;
import app.briefly.shared.domain.PhotoFocus;
import app.briefly.shared.domain.UserId;

/** 렌더링 직전에 남은 분석을 기다린다. 완료·실패·사용자 지정 사진은 다시 분석하지 않는다. */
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
        analysis.analyze(user, photo.id()).join();
        return brands.asset(user, photo.id()).map(Asset::focus).orElse(null);
    }
}
