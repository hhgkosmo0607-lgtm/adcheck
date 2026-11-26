package app.briefly.ad.application.port;
import java.util.List;
import app.briefly.ad.application.photo.PhotoPlanner.Photo;
import app.briefly.ad.domain.CopyResult;
import app.briefly.ad.domain.look.CreativeChoice;
import app.briefly.ad.domain.photo.PhotoPlan;
/** 카드별 사진 선택 결과와 사용량. 읽을 수 없는 답은 오류 또는 null. */
public interface PhotoPickerAi {
	PhotoPlan pick(CopyResult copy, List<Photo> photos);
	default PhotoPlan pick(CopyResult copy, List<Photo> photos, CreativeChoice choice) {
		return pick(copy, photos);
	}
}
