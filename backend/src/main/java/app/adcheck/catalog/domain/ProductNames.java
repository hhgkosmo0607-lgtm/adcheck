package app.adcheck.catalog.domain;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * 브랜드에 한꺼번에 올린 문서에서 AI가 붙인 제품 이름을 브랜드의 제품과 맞춘다.
 * 띄어쓰기·대소문자·기호를 무시하고 같으면 그 제품이다. 같은 것이 없으면, 한쪽 이름이 다른 쪽에 통째로 들어 있는 제품이
 * 하나뿐일 때만 그 제품으로 본다 ("데일리 크로스백"과 "모닝데이 데일리 크로스백"). 둘 이상이면 고르지 않는다.
 * 이름이 똑같은 제품이 여럿이면 목록의 앞쪽(최근에 고친 제품)을 고른다. 화면은 같은 이름의 제품이 있다고 알린다.
 */
public final class ProductNames {

	/** 새 제품 이름의 길이 한도 (제품 추가 화면과 같다) */
	public static final int MAX_NAME = 80;
	/** 겹침으로 맞출 때 짧은 쪽의 최소 글자 수 ("백"처럼 짧은 이름이 아무 제품에나 붙지 않게) */
	static final int MIN_OVERLAP = 3;

	private ProductNames() {
	}

	/** 비교용 열쇠: 글자와 숫자만 남기고 소문자로. 빈 이름이면 빈 글 */
	public static String key(String name) {
		return name == null ? "" : name.replaceAll("[^\\p{L}\\p{N}]+", "").toLowerCase(Locale.ROOT);
	}

	/** 새 제품 이름으로 쓸 글: 줄바꿈·겹친 공백을 줄이고 길이를 자른다. 쓸 글자가 없으면 비어 있다 */
	public static Optional<String> clean(String name) {
		if (key(name).isEmpty()) return Optional.empty();
		String out = name.replaceAll("\\s+", " ").strip();
		return Optional.of(out.length() > MAX_NAME ? out.substring(0, MAX_NAME).strip() : out);
	}

	/** AI가 붙인 이름에 맞는 제품. 없거나 여럿이 겹치면 비어 있다 */
	public static Optional<Product> match(String name, List<Product> products) {
		String key = key(name);
		if (key.isEmpty()) return Optional.empty();
		for (Product p : products) {
			if (key(p.name()).equals(key)) return Optional.of(p);
		}
		var overlapping = products.stream().filter(p -> {
			String other = key(p.name());
			String shorter = other.length() < key.length() ? other : key;
			return shorter.length() >= MIN_OVERLAP && (other.contains(key) || key.contains(other));
		}).toList();
		return overlapping.size() == 1 ? Optional.of(overlapping.get(0)) : Optional.empty();
	}
}
