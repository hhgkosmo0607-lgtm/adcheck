package app.adcheck.ad.domain.check;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import app.adcheck.shared.domain.wording.MedicalWords;

/** 감상과 구별해 근거를 확인해야 하는 수치·효능·기능 표현. */
public final class ConcreteClaims {
	private ConcreteClaims() {}

	private static final Pattern NUMBER = Pattern.compile("[0-9０-９%％]|(?:한|두|세|네|다섯|열)\\s*(?:배|분|초|시간|일|주|개월|년)|하루|즉시|즉각");
	private static final List<String> FUNCTIONS = List.of("효능", "효과", "개선", "완화", "예방", "흡수", "방수", "방풍", "보온", "차단", "인증", "특허", "수상", "판매량", "피부에 순", "피부에순", "안전", "성능");

	public static boolean requiresEvidence(String text) {
		if (text == null || text.isBlank()) return false;
		String lower = text.toLowerCase(Locale.ROOT);
		return NUMBER.matcher(lower).find() || contains(lower, Superlatives.SUPERLATIVES)
				|| contains(lower, EfficacyClaims.EFFICACY) || contains(lower, MedicalWords.WORDS)
				|| contains(lower, FUNCTIONS);
	}

	private static boolean contains(String text, List<String> terms) {
		return terms.stream().anyMatch(text::contains);
	}
}
