package app.briefly.page.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** 한국어 낱말 목록: 최상급·비교, 효능·보증, 남은 작업 메모, 광고 표시 문구. */
public final class KoreanLexicon implements Lexicon {

	private static final List<String> SUPERLATIVES = List.of("최고", "최초", "유일", "업계 최저", "최저가", "100%", "완벽", "무조건", "1위",
			"1등", "No.1", "넘버원", "독보적", "압도적", "역대급", "가장 저렴", "가장 빠른", "가장 많은", "타사보다", "타사 대비", "경쟁사보다",
			"누구보다");

	private static final List<String> CLAIMS = List.of("효과", "효능", "개선", "예방", "완화", "보장", "입증", "검증", "인증", "특허", "임상",
			"수상", "무독성", "항균", "살균", "방수", "친환경");

	private static final Pattern LEFTOVER = Pattern.compile(
			"\\[\\s*\\]|\\[[^\\]\\n]*(?:삽입|이미지|내용|작성|입력|TODO)[^\\]\\n]*\\]|TODO|\\{\\{[^}]*\\}\\}|○○|XXX"
					+ "|[(（][^)）\\n]*확인\\s*필요[^)）\\n]*[)）]"
					+ "|[(<][^)>\\n]*(?:사진|이미지|캡처|그림)[^)>\\n]*(?:넣|삽입|추가|자리|화면|예정)[^)>\\n]*[)>]"
					+ "|(?:사진|이미지|캡처|그림|내용|문구)\\s*(?:추가|삽입|작성|수정)\\s*예정|나중에\\s*(?:수정|추가|작성)"
					+ "|여기에\\s*[^.\\n]{0,20}(?:입력|작성|넣|적어|추가)[^.\\n ]*",
			Pattern.CASE_INSENSITIVE);

	private static final List<String> DISCLOSURES = List.of("협찬", "제공받아", "제공 받아", "제공받았", "제공 받았", "지원받아", "지원 받아",
			"원고료", "유료 광고", "유료광고", "광고입니다", "광고 포함", "광고를 포함", "체험단", "대가를 받", "소정의");
	/** "광고" 한 낱말만 따로 적은 표시: #광고, [광고], (광고), 한 줄에 "광고"만 있거나 "광고:"로 시작하는 줄 */
	private static final Pattern AD_MARK = Pattern.compile("#광고|[\\[(（<【]\\s*광고\\s*[\\])）>】]|(?m)^[ \\t]*광고[ \\t]*(?:$|[:·|/-])");

	@Override
	public List<String> disclosures(String text) {
		if (text == null) return List.of();
		var out = new ArrayList<>(present(DISCLOSURES, text));
		for (var m = AD_MARK.matcher(text); m.find();) out.add(m.group().strip());
		return out;
	}

	@Override
	public List<String> superlatives(String text) {
		return present(SUPERLATIVES, text);
	}

	@Override
	public List<String> claims(String text) {
		return present(CLAIMS, text);
	}

	@Override
	public List<String> leftovers(String text) {
		var out = new ArrayList<String>();
		if (text == null) return out;
		for (var m = LEFTOVER.matcher(text); m.find();) out.add(m.group());
		return out;
	}

	private static List<String> present(List<String> words, String text) {
		return text == null ? List.of() : words.stream().filter(text::contains).toList();
	}
}
