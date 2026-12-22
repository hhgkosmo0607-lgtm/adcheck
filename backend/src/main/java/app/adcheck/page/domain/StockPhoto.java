package app.adcheck.page.domain;

/** 제품의 근거나 제품 사진으로 쓰지 않는 참고 이미지. 페이지에 출처까지 함께 보관한다. */
public record StockPhoto(String provider, String providerPhotoId, String photographer, String photographerUrl,
		String photoPageUrl, String imageUrl, boolean stock) {

	public StockPhoto {
		stock = true;
	}

	public static final String PEXELS_URL = "https://www.pexels.com/";
}
