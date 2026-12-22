package app.adcheck.page.domain;

import java.util.Arrays;
import java.util.List;

import app.adcheck.shared.domain.ProductLine;

/**
 * 상세페이지의 업종별 구성. 업종마다 쓰는 구역과 그 순서가 다르다. 블로그 글은 업종과 관계없이 같은 구성이다.
 * 업종은 AI가 고르지 않는다: 셀러가 고르거나, 고르지 않으면 제품의 업종({@link ProductLine}, 마지막 광고 장르로 정해진다)으로 코드가 정한다 ({@link #of}).
 *
 * @param label   화면에 보이는 업종 이름 ("의류")
 * @param hint    만들기 화면에서 이 구성 아래에 보이는 한 줄 설명 (들어가는 구역)
 * @param line    이 구성을 쓰는 제품 업종. 상수 이름과 같다 (화면이 서버의 추천 값을 그대로 쓴다)
 * @param layout  상세페이지에 놓이는 구역과 순서
 * @param notices 이 업종의 상세페이지에 코드가 늘 붙이는 고지 (구매 안내 구역). AI가 쓰지 않는다
 */
public enum PageCategory {
	GENERAL("일반", "특징 · 상세 정보 · 사용법", ProductLine.GENERAL, List.of(SectionKind.HERO, SectionKind.FEATURE, SectionKind.SPECS, SectionKind.HOWTO, SectionKind.PURCHASE),
			List.of()),
	CLOTHING("의류", "특징 · 핏·소재 · 사이즈 표 · 세탁·관리", ProductLine.CLOTHING, List.of(SectionKind.HERO, SectionKind.FEATURE, SectionKind.FIT, SectionKind.SIZE, SectionKind.SPECS,
			SectionKind.CARE, SectionKind.PURCHASE), List.of()),
	/** 고지는 화장품법 시행규칙 별표 3의 공통 사용상 주의사항 */
	COSMETICS("화장품", "특징 · 핵심 성분 · 사용법 · 전성분 · 사용 시 주의사항(자동)", ProductLine.COSMETICS, List.of(SectionKind.HERO, SectionKind.FEATURE, SectionKind.INGREDIENTS, SectionKind.HOWTO,
			SectionKind.INGREDIENT_LIST, SectionKind.SPECS, SectionKind.PURCHASE), List.of(
					"화장품 사용 시 또는 사용 후 직사광선에 의하여 사용부위가 붉은 반점, 부어오름 또는 가려움증 등의 이상 증상이나 부작용이 있는 경우 전문의 등과 상담할 것",
					"상처가 있는 부위 등에는 사용을 자제할 것",
					"어린이의 손이 닿지 않는 곳에 보관하고, 직사광선을 피해서 보관할 것")),
	FOOD("식품", "특징 · 원재료 · 영양정보 · 먹는 법·보관 · 소비기한 안내(자동)", ProductLine.FOOD,
			List.of(SectionKind.HERO, SectionKind.FEATURE, SectionKind.RAW_MATERIALS, SectionKind.NUTRITION,
					SectionKind.HOWTO, SectionKind.SPECS, SectionKind.PURCHASE),
			List.of("소비기한·보관 방법은 제품 표시를 확인해 주세요."));

	private final String label;
	private final String hint;
	private final ProductLine line;
	private final List<SectionKind> layout;
	private final List<String> notices;

	PageCategory(String label, String hint, ProductLine line, List<SectionKind> layout, List<String> notices) {
		this.label = label;
		this.hint = hint;
		this.line = line;
		this.layout = layout;
		this.notices = notices;
	}

	public String label() {
		return label;
	}

	public String sectionLabel(SectionKind section) {
		return this == FOOD && section == SectionKind.HOWTO ? "먹는 법·보관" : section.label();
	}

	/** 블로그·받은 글은 구성 없이도 제품 업종에 맞춰 검수한다. */
	public boolean checksFood(ProductLine productLine) {
		return this == FOOD || productLine == ProductLine.FOOD;
	}

	List<SectionKind> copiedSections() {
		return layout.stream().filter(SectionKind::copiesFacts).toList();
	}

	public String hint() {
		return hint;
	}

	public List<String> notices() {
		return notices;
	}

	/** 예전 글(업종 없이 만든 글)은 일반 구성으로 본다 */
	public static PageCategory orGeneral(PageCategory category) {
		return category == null ? GENERAL : category;
	}

	/** 제품 업종의 구성. 업종을 모르면 일반 */
	public static PageCategory of(ProductLine line) {
		return Arrays.stream(values()).filter(c -> c.line == line).findFirst().orElse(GENERAL);
	}

	/** 이 종류의 글에 이 구역이 들어갈 수 있는지. 상세페이지는 업종 구성에 있는 구역만 */
	public boolean allows(PageKind kind, SectionKind section) {
		return kind.allows(section) && (!kind.rendered() || layout.contains(section));
	}

	/** 구역을 놓는 순서. 상세페이지는 업종 구성의 순서, 블로그는 구역 종류에 적힌 순서 */
	public int rank(PageKind kind, SectionKind section) {
		int at = kind.rendered() ? layout.indexOf(section) : -1;
		return at >= 0 ? at : layout.size() + section.ordinal();
	}

	/** AI에 알려 줄 구역 이름 목록 ("HERO, FEATURE, …") */
	public String layoutNames() {
		return String.join(", ", layout.stream().map(SectionKind::name).toList());
	}
}
