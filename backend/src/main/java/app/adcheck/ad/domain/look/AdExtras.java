package app.adcheck.ad.domain.look;

import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

import app.adcheck.ad.domain.context.CreativeMaterial;
import app.adcheck.ad.domain.context.OfferMaterial;
import app.adcheck.ad.domain.context.ReviewMaterial;

/** 혼합형의 선택 자료. 기존 후기·혜택 값과 검사 객체를 그대로 쓴다. */
public record AdExtras(CreativeEvidence.Review review, CreativeEvidence.Offer offer) {
    public AdExtras {
        if (review != null && review.quote().length() > 120)
            throw new IllegalArgumentException("후기 원문은 120자 이내로 적어주세요");
    }
    public List<CreativeMaterial> materials() {
        return Stream.<CreativeMaterial>of(review == null ? null : new ReviewMaterial(review),
                offer == null ? null : new OfferMaterial(offer, true)).filter(Objects::nonNull).toList();
    }
}
