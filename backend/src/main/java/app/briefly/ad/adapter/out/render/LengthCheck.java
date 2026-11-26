package app.briefly.ad.adapter.out.render;

import java.util.List;
import app.briefly.ad.application.port.RenderException;
import app.briefly.ad.domain.CardSpec;
import app.briefly.ad.domain.look.CreativeChoice;
import app.briefly.ad.domain.CopyResult;
import app.briefly.ad.domain.SlotCopy;
import app.briefly.ad.domain.SlotSpec;
import app.briefly.ad.domain.check.CopyValidator;

/** 그리기 전에 카피의 카드 수와 칸별 길이를 확인한다. */
final class LengthCheck {
	/** 엔진과 같은 규격으로 한 번 더 확인. 넘치면 잘라내지 않고 실패. */
	static void checkLengths(CopyResult copy) {
		checkLengths(copy, null);
	}

	static void checkLengths(CopyResult copy, CreativeChoice choice) {
		List<CardSpec> specs;
		try {
			specs = copy.specs(choice);
		} catch (IllegalArgumentException e) {
			throw new RenderException("카드 수가 틀 규격과 다릅니다");
		}
		if (copy.cards().size() != specs.size()) {
			throw new RenderException("카드 수가 틀 규격과 다릅니다");
		}
		for (int i = 0; i < specs.size(); i++) {
			for (SlotSpec ss : specs.get(i).slots()) {
				SlotCopy s = copy.cards().get(i).slot(ss.name());
				if (s != null && CopyValidator.length(s.text()) > ss.maxLength()) {
					throw new RenderException((i + 1) + "번 카드 " + ss.name() + " 칸이 최대 " + ss.maxLength() + "자를 넘습니다");
				}
			}
		}
	}
}
