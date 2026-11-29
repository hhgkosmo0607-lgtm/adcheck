package app.adcheck.page.domain;

import java.util.List;

/** 검수에 쓰는 낱말 목록. 언어마다 구현을 갈아 끼운다. */
public interface Lexicon {

	/** 글에 있는 최상급·비교 낱말 ("최고", "타사보다") */
	List<String> superlatives(String text);

	/** 글에 있는 효능·보증 낱말 ("효과", "인증"). 근거 번호가 있어야 쓸 수 있다 */
	List<String> claims(String text);

	/** 글에 남은 작업 메모 ("TODO", "(확인 필요)") */
	List<String> leftovers(String text);

	/** 글에 있는 광고 표시 문구 ("협찬", "제공받아", "#광고"). 협찬 글에 하나도 없으면 검수에서 걸린다 */
	List<String> disclosures(String text);
}
