package app.briefly.catalog.domain;

import java.util.Set;

import app.briefly.shared.domain.error.BadRequestException;

/** 올릴 수 있는 사진 형식과 최소 해상도. 크기 한도는 스프링 multipart 설정에 맡긴다. */
public final class PhotoRules {
	private PhotoRules() {}
	/** 제품 사진에는 브랜드 로고를 넣지 않는다. */
	public static void requireProductKind(Asset.Kind kind) {
		if (kind == Asset.Kind.LOGO) throw new BadRequestException("로고는 브랜드 등록에서 올려주세요");
	}
	public static void requireEditableKind(Asset.Kind kind) {
		if (kind == Asset.Kind.LOGO) throw new BadRequestException("사진 종류를 골라주세요");
	}
	public static void requireOwn(boolean own) {
		if (!own) throw new BadRequestException("내가 판매하는 상품의 사진만 가져올 수 있어요. 확인에 체크해주세요");
	}

	public static final int MIN_SIDE = 400;
	public static void requireSize(int width, int height) {
		if (Math.min(width, height) < MIN_SIDE)
			throw new BadRequestException("사진이 너무 작아요. 짧은 쪽이 400px 이상인 사진을 올려 주세요");
	}
	public static String extension(String type) {
		if (type == null || !Set.of("image/jpeg", "image/png", "image/webp").contains(type))
			throw new BadRequestException("JPEG, PNG, WebP 이미지만 올릴 수 있습니다");
		return switch (type) { case "image/png" -> "png"; case "image/webp" -> "webp"; default -> "jpg"; };
	}
}
