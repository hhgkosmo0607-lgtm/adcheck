package app.adcheck.ad.application.port;
import java.util.List;
import app.adcheck.ad.application.photo.PhotoPlanner.Photo;
import app.adcheck.ad.domain.CopyResult;
import app.adcheck.ad.domain.look.CreativeChoice;
import app.adcheck.ad.domain.photo.PhotoPlan;
import app.adcheck.shared.domain.ai.LlmUsage;
import app.adcheck.shared.domain.ai.UsageCarrying;
/** 카드별 사진 선택 결과와 사용량. 읽을 수 없는 답은 오류 또는 null. */
public interface PhotoPickerAi {
	PhotoPlan pick(CopyResult copy, List<Photo> photos);
	default PhotoPlan pick(CopyResult copy, List<Photo> photos, CreativeChoice choice) {
		return pick(copy, photos);
	}
	/**
	 * 고르고 사용량 줄을 usages에 더한다: 답을 쓰지 못했거나(null·오류) 예비로 넘기기 전에 실패한 시도까지 모두.
	 * 기본 구현은 계획의 사용량(PhotoPlan.usage)과 실패 예외가 지닌 줄을 더한다.
	 */
	default PhotoPlan pick(CopyResult copy, List<Photo> photos, CreativeChoice choice, List<LlmUsage> usages) {
		PhotoPlan plan;
		try {
			plan = pick(copy, photos, choice);
		} catch (RuntimeException e) {
			usages.addAll(UsageCarrying.of(e));
			throw e;
		}
		if (plan != null && plan.usage() != null) usages.add(plan.usage());
		return plan;
	}
}
