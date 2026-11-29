package app.adcheck.ad.adapter.out.ai;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import tools.jackson.databind.json.JsonMapper;

import app.adcheck.ad.adapter.out.ai.PromptAssembler;
import app.adcheck.ad.application.photo.PhotoPlanner.Photo;
import app.adcheck.ad.application.port.PhotoPickerAi;
import app.adcheck.ad.domain.CardCopy;
import app.adcheck.ad.domain.CardSpec;
import app.adcheck.ad.domain.CopyResult;
import app.adcheck.ad.domain.PhotoKind;
import app.adcheck.ad.domain.SlotCopy;
import app.adcheck.ad.domain.context.AdPhoto;
import app.adcheck.ad.domain.look.CreativeChoice;
import app.adcheck.ad.domain.photo.PhotoPlan;
import app.adcheck.ad.domain.photo.PhotoRules;
import app.adcheck.platform.ai.AiUsages;
import app.adcheck.platform.ai.LlmCall;
import app.adcheck.platform.ai.LlmClient;
import app.adcheck.platform.ai.LlmImage;
import app.adcheck.platform.ai.LlmJson;
import app.adcheck.platform.ai.LlmResult;
import app.adcheck.platform.image.ImageShrink;
import app.adcheck.shared.domain.ai.LlmUsage;
import app.adcheck.shared.domain.ai.Stage;

/** 사진 지시문·이미지 전송과 답 해석. */
public class PromptPhotoPicker implements PhotoPickerAi {
	private final LlmClient llm;
	private final PromptAssembler prompts;
	private final JsonMapper mapper;

	public PromptPhotoPicker(LlmClient llm, PromptAssembler prompts, JsonMapper mapper) {
		this.llm = llm;
		this.prompts = prompts;
		this.mapper = mapper;
	}

	private record Dto(List<PhotoDto> photos, List<CardDto> cards) {
	}

	/** @param type 사진 종류 (PRODUCT·SCENE·DETAIL·RESULT·MOOD, prompts/v1/photo.md). 고를 때 AI가 참고하는 값이라 저장하지 않는다 */
	private record PhotoDto(String id, Boolean usable, String type, String reason) {
	}

	private record CardDto(Integer index, String photo) {
	}

	public PhotoPlan pick(CopyResult copy, List<Photo> photos) {
		return pick(copy, photos, null);
	}

	@Override
	public PhotoPlan pick(CopyResult copy, List<Photo> photos, CreativeChoice choice) {
		return pick(copy, photos, choice, new ArrayList<>());
	}

	/** 답을 읽지 못해도(null·오류) 호출의 사용량 줄은 usages에 남는다. 실패한 시도도 함께 */
	@Override
	public PhotoPlan pick(CopyResult copy, List<Photo> photos, CreativeChoice choice, List<LlmUsage> usages) {
		return parse(AiUsages.call(llm, call(copy, photos, choice), usages), copy, photos, choice);
	}
	private LlmCall call(CopyResult copy, List<Photo> photos, CreativeChoice choice) {
		var u = new StringBuilder();
		u.append("## 카드\n");
		List<CardSpec> specs = copy.specs(choice);
		boolean fixedCover = PhotoRules.fixesCover(copy, choice);
		for (int i = 0; i < copy.cards().size(); i++) {
			CardCopy c = copy.cards().get(i);
			PhotoKind hint = i < specs.size() ? specs.get(i).photoKind() : null;
			u.append(c.index()).append(". ").append(c.role().label());
			u.append(hint == null ? " (사진 없음)" : " (사진 가능)");
			if (choice != null && choice.usesCardFlow() && hint != null) u.append(" [우선 사진 종류: ").append(hint.name()).append("]");
			if (i == 0 && fixedCover) u.append(" [p1로 정해짐]");
			if (copy.template().requiresRolePhotos() && c.role().scenePhotoOnly()) u.append(" [SCENE 사진만]");
			if (copy.subject() != null) {
				int owner = copy.subject().productIndex(c.index(), copy.cards().size());
				if (owner >= 0) u.append(" [제품 ID: ").append(copy.subject().productIds().get(owner)).append("]");
			}
			u.append(" — ").append(text(c)).append('\n');
		}
		if (copy.template().screenPhotos()) {
			// 앱·서비스 광고에서는 그 서비스의 화면 캡처가 곧 제품 사진이다 (실제 광고에서 캡처를 전부 빼 버렸다)
			u.append("\n## 광고 종류: 프로그램·앱·서비스\n이 광고의 제품은 앱·웹 서비스다. 그 서비스의 화면 캡처가 제품 사진이므로,"
					+ " 화면 캡처이거나 글자가 많다는 이유로 빼지 않는다. 흐리거나 이 서비스와 관계없는 화면만 뺀다.\n");
		}
		if (fixedCover) {
			// 사용자 결정(10/21): 맨 앞 사진이 대표다. 서버도 표지를 p1로 고정한다
			u.append("\n## 표지\n사용자가 맨 앞에 둔 p1이 대표 사진이라 1번 표지에 쓴다. p1은 다른 카드에 고르지 않는다. 나머지 카드만 고른다.\n");
		}
		if (copy.template().requiresRolePhotos()) {
			u.append("\n## 혼합형\n한 사진은 한 카드에만 쓴다. 생활 장면 카드는 SCENE(쓰는 모습·생활 속) 사진만 고른다."
					+ " 상세 정보 카드는 소재·구성이 보이는 디테일 사진, 후기 인용·혜택 조건 카드는 분위기가 맞는 사진을 고르고 없으면 비운다.\n");
		}
		u.append("\n## 사진 (첨부한 순서대로, p1이 맨 앞)\n");
		List<LlmImage> images = new ArrayList<>();
		for (int i = 0; i < photos.size(); i++) {
			Photo p = photos.get(i);
			u.append("p").append(i + 1).append(": 자동 분류 ").append(kindLabel(p.asset().kind()))
					.append(" / 제품 ID: ").append(p.asset().productId()).append('\n');
			images.add(ImageShrink.shrink(p.bytes(), p.asset().contentType()));
		}
		return new LlmCall(Stage.PHOTO, prompts.photoSystem(), u.toString(), true, 0.2, images);
	}

	/** AI 답을 검사해 계획으로 만든다. 쓸 수 없으면 null. */
	PhotoPlan parse(LlmResult res, CopyResult copy, List<Photo> photos) {
		return parse(res, copy, photos, null);
	}

	private PhotoPlan parse(LlmResult res, CopyResult copy, List<Photo> photos, CreativeChoice choice) {
		Dto dto = LlmJson.parse(mapper, res.text(), Dto.class);
		if (dto.cards() == null) return null;
		Map<String, Photo> byId = new HashMap<>();
		for (int i = 0; i < photos.size(); i++) byId.put("p" + (i + 1), photos.get(i));

		List<PhotoPlan.Excluded> excluded = new ArrayList<>();
		var unusable = new HashSet<String>();
		if (dto.photos() != null) {
			for (PhotoDto p : dto.photos()) {
				if (p.id() == null || !byId.containsKey(p.id()) || !Boolean.FALSE.equals(p.usable())) continue;
				unusable.add(p.id());
				AdPhoto a = byId.get(p.id()).asset();
				excluded.add(new PhotoPlan.Excluded(a.id(), a.originalName(), p.reason() == null ? "광고에 맞지 않음" : p.reason()));
			}
		}
		List<CardSpec> specs = copy.specs(choice);
		Map<Integer, UUID> cards = new LinkedHashMap<>();
		var used = new HashSet<String>();
		// 카드 순서대로: 같은 사진을 두 카드에 고르면 앞 카드(표지·제품 쪽)에만 쓴다
		List<CardDto> ordered = dto.cards().stream().filter(c -> c.index() != null)
				.sorted(Comparator.comparing(CardDto::index)).toList();
		for (CardDto c : ordered) {
			if (c.index() == null || c.photo() == null) continue;
			int i = c.index() - 1;
			// 사진 가능한 카드에만, 있는 사진만, 쓸 수 있다고 한 사진만
			if (i < 0 || i >= specs.size() || specs.get(i).textOnly()) continue;
			if (!byId.containsKey(c.photo()) || unusable.contains(c.photo())
					|| !PhotoRules.matchesSubject(copy, c.index(), byId.get(c.photo()).asset()) || !used.add(c.photo())) continue;
			cards.put(c.index(), byId.get(c.photo()).asset().id());
		}
		return new PhotoPlan(cards, excluded, true, res.usage());
	}

	/** 긴 변을 MAX_SIDE로 줄여 JPEG로. 읽을 수 없는 형식(WebP 등)은 원본 그대로 보낸다. */

	private static String text(CardCopy c) {
		var parts = new ArrayList<String>();
		for (SlotCopy s : c.slots()) if (s.text() != null && !s.text().isBlank()) parts.add(s.text());
		return String.join(" / ", parts);
	}

	private static String kindLabel(AdPhoto.Kind k) {
		return switch (k) {
			case PRODUCT -> "제품 전체";
			case SCENE -> "사용 장면";
			case DETAIL -> "디테일";
			case LOGO -> "로고";
		};
	}
}
