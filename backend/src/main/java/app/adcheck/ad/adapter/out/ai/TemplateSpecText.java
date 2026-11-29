package app.adcheck.ad.adapter.out.ai;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import app.adcheck.ad.domain.CardSpec;
import app.adcheck.ad.domain.SlotSpec;
import app.adcheck.ad.domain.TemplateType;

/** 카드 틀의 역할·칸·글자 수 제한을 글로 만든다. */
final class TemplateSpecText {

	private TemplateSpecText() {
	}

	static String templateSpec(TemplateType t, List<CardSpec> specs) {
		return templateSpec(t, specs, Map.of());
	}

	/** @param cardFacts 카드 번호 → 그 카드가 쓸 사실 번호 (혼합형 특징 카드). 카드 줄 끝에 표시한다 */
	static String templateSpec(TemplateType t, List<CardSpec> specs, Map<Integer, String> cardFacts) {
		var s = new StringBuilder();
		s.append(t.label()).append(" (").append(specs.size()).append("장)\n");
		int n = 0;
		for (CardSpec c : specs) {
			s.append(++n).append(". ").append(c.role().name()).append("(").append(c.role().label()).append(")");
			if (c.allowGeneralKnowledge()) s.append(" [일반 지식 가능]");
			s.append(" — ");
			var parts = new ArrayList<String>();
			for (SlotSpec slot : c.slots()) {
				parts.add(slot.name() + (slot.required() ? "" : "(선택)") + " 최대 " + slot.maxLength() + "자"
						+ (slot.claim() ? " [근거 필요]" : ""));
			}
			// 글 없는 사진 카드(혼합형의 사진형 모양)
			s.append(parts.isEmpty() ? "글 없음 (slots는 빈 목록 [])" : String.join(", ", parts));
			String fact = cardFacts.get(n);
			if (fact != null) s.append(" [이 카드는 ").append(fact).append("만: factIds=[").append(fact).append("]]");
			s.append('\n');
		}
		s.append("캡션 최대 ").append(TemplateType.CAPTION_MAX).append("자, 해시태그 최대 ").append(TemplateType.HASHTAG_MAX)
				.append("개");
		return s.toString();
	}

}
