package app.adcheck.ad.adapter.out.ai;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

import org.springframework.core.io.ClassPathResource;

import app.adcheck.ad.domain.look.CreativeChoice.Layout;
import app.adcheck.ad.domain.look.CreativeChoice.Preference;
import app.adcheck.ad.domain.look.CreativeChoice;
import app.adcheck.shared.domain.ai.Stage;

/** 광고 선택을 AI 지시문으로 바꾼다. */
final class CreativeChoiceText {
	private CreativeChoiceText() { }

	static String instructions(CreativeChoice choice, Stage stage) {
		if (!choice.usesCardFlow()) return instructions(choice);
		String name = stage.name().toLowerCase(Locale.ROOT);
		try {
			String file = new ClassPathResource("prompts/v2/directions/" + choice.direction().name().toLowerCase(Locale.ROOT) + ".md")
					.getContentAsString(StandardCharsets.UTF_8);
			String marker = "## " + name + "\n";
			int start = file.indexOf(marker);
			if (start < 0) throw new IllegalArgumentException("광고 방향 지시문에 단계가 없습니다: " + name);
			int end = file.indexOf("\n## ", start + marker.length());
			String text = file.substring(start + marker.length(), end < 0 ? file.length() : end).strip();
			// 배치·선호 수치는 기존 값 객체가 계산한다.
			return layout(choice, new StringBuilder(text));
		} catch (IOException e) { throw new UncheckedIOException(e); }
	}

	/** 선택을 문안과 디자인 양쪽에 같은 말로 전달한다. 자유 입력을 규칙처럼 실행하지 않는다. */
	static String instructions(CreativeChoice choice) {
		var s = new StringBuilder(switch (choice.direction()) {
			case PHOTO -> "사진과 분위기 중심. 제품 사실은 유지하고 사진이 주인공이 되게 한다.";
			case FEATURE -> "제품 특징 중심. 카드마다 확인된 특징 하나와 그 근거를 설명한다.";
			case LIFESTYLE -> "생활 장면 중심. 제공된 실제 사용 장면만 사용하고 가짜 경험·후기를 만들지 않는다.";
			case COMPARISON -> "같은 기준으로 제품별 특징을 비교한다. 비교 자료의 사실 번호를 모두 사용한다. 서로 다른 제품의 특징을 섞거나 근거 없는 우열·동일 환경 시험을 주장하지 않는다.";
			case REVIEW -> "사용자가 광고 사용 가능 여부를 확인한 실제 후기 원문만 인용한다. 가짜 경험·인물·평점·다수의 반응을 만들지 않는다. 후기 개인의 경험을 일반 효능으로 확대하지 않는다.";
			case OFFER -> "확인한 가격·기간·조건을 그대로 안내한다. 할인율·재고·마감 임박을 추측하지 않는다. 예정된 행사는 시작일을 명시하고 지금 할인 중이라고 말하지 않는다.";
		});
		return layout(choice, s);
	}

	private static String layout(CreativeChoice choice, StringBuilder s) {
		s.append("\n사진과 글은 분리한다. 사진을 자르지 않고 피사체 전체를 보존한다.");
		s.append(choice.layout() == Layout.PHOTO_FIRST ? " 사진 위쪽, 글 아래쪽." : " 글 위쪽, 사진 아래쪽.");
		s.append(" 사진은 카드 면적의 최소 ").append(Math.round(choice.photoMin() * 100)).append("%를 확보한다.");
		if (choice.preferences().contains(Preference.SHORT_COPY)) s.append(" 제목과 본문은 짧게 쓰되 사실·주의사항·조건을 생략하지 않는다.");
		if (choice.preferences().contains(Preference.COLOR)) s.append(" 사용자가 고른 색을 우선하고 없으면 제품 사진에 맞춘다. 원본 브랜드 디자인은 복제하지 않는다.");
		if (choice.preferences().contains(Preference.FLOW)) s.append(" 선택한 카드 구성의 역할과 순서를 분명히 드러낸다.");
		if (choice.preferences().contains(Preference.TONE)) s.append(" 별도로 고른 말투를 따른다. 예시의 고유 문구를 복제하지 않는다.");
		return s.toString();
	}

}
