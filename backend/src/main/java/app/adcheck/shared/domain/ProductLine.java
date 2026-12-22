package app.adcheck.shared.domain;

/**
 * 제품의 업종. 상세페이지는 업종마다 구역과 순서가 다르다.
 * 업종은 제품의 마지막 광고 장르로 정한다: 장르→업종은 ad의 {@code Genre}가, 업종→상세페이지 구성은 page의 {@code PageCategory}가 안다.
 * 상수 이름은 상세페이지 구성(PageCategory) 이름과 같아서, 화면은 서버가 보낸 값을 그대로 처음 구성으로 쓴다.
 */
public enum ProductLine {
	GENERAL, CLOTHING, COSMETICS, FOOD
}
