package app.adcheck.ad.domain.check;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import app.adcheck.ad.domain.context.AdFact;

/** 화장품의 의학·기능성·시험 근거 표현 검사. */
final class CosmeticsRules implements ComplianceRule {
	/**
	 * 화장품: 기능성 화장품(식약처 심사·보고)만 쓸 수 있는 효능 (화장품법 시행규칙 별표5).
	 * 근거 있는 사실에 '기능성'과 같은 말이 함께 있을 때만 쓸 수 있다 (예: 사실 "미백·주름 개선 이중 기능성").
	 */
	static final List<String> BEAUTY_FUNCTIONAL = List.of(
			"기능성", "미백", "화이트닝", "기미", "주근깨", "주름", "링클", "자외선 차단", "자외선차단", "spf", "pa+",
			"탈모", "여드름", "튼살", "제모", "염모");
	/** 화장품: 질병 진단·치료·예방이나 의학적 효능으로 보이는 표현 (MEDICAL에 더해). 어떤 경우에도 쓸 수 없다. */
	static final List<String> BEAUTY_MEDICAL = List.of(
			"습진", "건선", "피부염", "무좀", "발진", "가려움", "홍조", "알레르기", "모낭충", "상처", "흉터", "소염", "항염",
			"진통", "살균", "소독", "발모", "육모", "독소", "디톡스", "해독", "지방 분해", "지방분해", "셀룰라이트",
			"체지방", "혈액순환", "노화 방지", "노화방지", "회춘");
	/** 화장품: 의약품으로 오인하게 하는 표현. 어떤 경우에도 쓸 수 없다 ('약'은 따로 단어 단위로 본다). */
	static final List<String> BEAUTY_DRUG = List.of("재생", "세포", "약용", "약국", "줄기세포", "dna", "유전자", "호르몬");
	/**
	 * '약'이 낱말로 쓰인 경우 (바르는 약, 약처럼, 약이에요, 약 같은). 약산성·약간·예약·약속·약해진·'약 2주'·'약 한 달'(대략)은 잡지 않는다.
	 */
	static final Pattern DRUG_WORD = Pattern.compile("(?<![가-힣])약(?=$|[^가-힣\\s\\d]|이|을|처럼|같|으로|보다|\\s*(같|처럼|대신))");
	/** 화장품: 피부 속 침투·즉각 효과·절대 표현. 어떤 경우에도 쓸 수 없다 (최고·유일 같은 최상급은 SUPERLATIVES에서 본다). */
	static final List<String> BEAUTY_ABSOLUTE = List.of(
			"침투", "피부 속", "피부속", "진피", "피하층", "피하지방", "깊숙이", "즉각", "즉효", "단번에", "하룻밤 만에",
			"무자극", "자극 없", "자극 제로", "부작용");
	/** 화장품: 의사·약사·의료기관·전문가. 근거 있는 사실에 같은 말이 있을 때(시험 결과 인용)만 쓸 수 있고, 추천·보증으로는 쓸 수 없다. */
	static final List<String> BEAUTY_EXPERT = List.of("의사", "약사", "전문의", "피부과", "의료진", "병원", "전문가");
	static final List<String> ENDORSE = List.of("추천", "권장", "권유", "공인", "인정", "보증", "선택한", "쓰는");
	/** 화장품: 근거(시험·인증)가 있어야 쓸 수 있는 효능·품질 표현 (EFFICACY에 더해) */
	static final List<String> BEAUTY_EVIDENCE = List.of("진정", "천연", "항산화", "임상", "인체적용", "피부 장벽", "피부장벽",
			"비건", "논코메도");

	@Override
	public void check(Checked checked, List<Problem> out) {
		String lower = checked.lower();
		String withoutNames = checked.withoutNames();
		List<AdFact> allowedBy = checked.allowedBy();
		for (String term : BEAUTY_MEDICAL) {
			if (lower.contains(term)) {
				out.add(checked.issue("질병 예방·치료 표현", "화장품 광고에는 '" + term + "' 같은 질병·의학적 효능 표현을 쓸 수 없습니다"));
			}
		}
		for (String term : BEAUTY_DRUG) {
			if (lower.contains(term)) {
				out.add(checked.issue("의약품 오인 표현", "'" + term + "'은(는) 화장품을 의약품으로 오인하게 하는 표현이라 쓸 수 없습니다"));
			}
		}
		if (DRUG_WORD.matcher(lower).find()) {
			out.add(checked.issue("의약품 오인 표현", "화장품을 '약'에 빗대면 의약품으로 오인하게 해서 쓸 수 없습니다"));
		}
		for (String term : BEAUTY_ABSOLUTE) {
			if (lower.contains(term)) {
				out.add(checked.issue("침투·즉각·절대 효과", "'" + term + "'처럼 피부 속 침투·즉각 효과·절대적 안전을 말하는 표현은 화장품 광고에 쓸 수 없습니다"));
			}
		}
		for (String term : BEAUTY_EXPERT) {
			if (!lower.contains(term)) continue;
			if (ENDORSE.stream().anyMatch(lower::contains)) {
				out.add(checked.issue("의사·전문가 추천", "화장품 광고에 의사·약사·의료기관·전문가가 추천·보증·사용한다는 표현은 쓸 수 없습니다"));
			} else if (allowedBy.stream().noneMatch(f -> f.content().toLowerCase(Locale.ROOT).contains(term))) {
				out.add(checked.issue("의사·전문가 추천",
						"'" + term + "'은(는) 사실 목록의 시험 결과에 그 말이 있을 때 그 내용대로만 쓸 수 있습니다"));
			}
		}
		for (String term : BEAUTY_FUNCTIONAL) {
			if (withoutNames.contains(term) && allowedBy.stream().noneMatch(f -> {
				String c = f.content().toLowerCase(Locale.ROOT);
				return c.contains("기능성") && c.contains(term);
			})) {
				out.add(checked.issue("기능성 효능",
						"'" + term + "'은(는) 기능성 화장품(식약처 심사·보고)만 쓸 수 있습니다. 사실 목록에 기능성 인증이 있을 때 그 내용대로 쓰세요"));
			}
		}
		for (String term : BEAUTY_EVIDENCE) {
			if (withoutNames.contains(term) && allowedBy.stream().noneMatch(f -> f.content().toLowerCase(Locale.ROOT).contains(term))) {
				out.add(checked.issue("근거 없는 효능",
						"'" + term + "'은(는) 사실 목록에 시험·인증 근거가 있을 때만 쓸 수 있습니다. 사실에 적힌 그대로 쓰세요"));
			}
		}
	}
}
