package app.adcheck.ad.application.photo;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.Color;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import app.adcheck.ad.domain.context.AdPhoto;
import app.adcheck.ad.domain.photo.PhotoPlan;
import app.adcheck.ad.domain.CardCount;
import app.adcheck.ad.domain.photo.PhotoSelection;
import app.adcheck.shared.domain.ai.Stage;
import app.adcheck.ad.adapter.out.ai.PromptAssembler;
import app.adcheck.support.Samples;
import app.adcheck.support.ScriptedLlmClient;

/** 사진 고르기: AI가 사진을 보고 고르고, 이상한 답은 걸러내고, 실패하면 사진 종류대로. */
class PhotoPlannerTest {

	final JsonMapper mapper = JsonMapper.builder().build();

	final PhotoPlanner.Photo front = photo(AdPhoto.Kind.PRODUCT, "정면.jpg");
	final PhotoPlanner.Photo blurry = photo(AdPhoto.Kind.PRODUCT, "흔들림.jpg");
	final PhotoPlanner.Photo scene = photo(AdPhoto.Kind.SCENE, "책상위.jpg");
	final List<PhotoPlanner.Photo> photos = List.of(front, blurry, scene);

	@Test
	void photoOnlyUsesFirstTenUploadsAndIgnoresLaterRepresentative() {
		var assets = java.util.stream.IntStream.range(0, 12).mapToObj(i -> photo(i == 11 ? AdPhoto.Kind.PRODUCT : AdPhoto.Kind.DETAIL, "사진" + i)).toList();
		var t = app.adcheck.ad.domain.TemplateType.PHOTO_ONLY;
		var cards = java.util.stream.IntStream.range(0, 10).mapToObj(i -> new app.adcheck.ad.domain.CardCopy(i + 1,
				t.cards(10).get(i).role(), app.adcheck.ad.domain.PhotoKind.PRODUCT, List.of())).toList();
		var llm = new ScriptedLlmClient();
		var plan = planner(llm).plan(new app.adcheck.ad.domain.CopyResult(t, cards, "캡션", List.of()), assets);
		assertThat(plan.cards()).hasSize(10);
		for (int i = 0; i < 10; i++) assertThat(plan.cards()).containsEntry(i + 1, assets.get(i).asset().id());
		assertThat(llm.count(Stage.PHOTO)).isZero();
	}

	@Test
	void photoOnlyKeepsUserOrderWithoutAi() {
		var t = app.adcheck.ad.domain.TemplateType.PHOTO_ONLY;
		var cards = java.util.stream.IntStream.range(0, 3).mapToObj(i -> new app.adcheck.ad.domain.CardCopy(i + 1,
				t.cards(3).get(i).role(), app.adcheck.ad.domain.PhotoKind.PRODUCT, List.of())).toList();
		var copy = new app.adcheck.ad.domain.CopyResult(t, cards, "캡션", List.of());
		var llm = new ScriptedLlmClient();
		var plan = planner(llm).plan(copy, List.of(scene, front, blurry), app.adcheck.shared.domain.PhotoUse.ALL);
		// 맨 앞 사진이 표지: 종류가 대표(PRODUCT)인 사진을 앞으로 옮기지 않는다
		assertThat(plan.cards()).containsEntry(1, scene.asset().id()).containsEntry(2, front.asset().id()).containsEntry(3, blurry.asset().id());
		assertThat(plan.usage()).isNull();
		assertThat(plan.byAi()).isFalse();
		assertThat(llm.count(Stage.PHOTO)).isZero();
	}

	@Test
	void aiPicksPhotosAndExcludedOnesComeWithReasons() {
		var llm = new ScriptedLlmClient().on(Stage.PHOTO, """
				{"photos": [{"id": "p1", "usable": true, "reason": "정면이 선명"},
				            {"id": "p2", "usable": false, "reason": "흔들려서 흐림"},
				            {"id": "p3", "usable": true, "reason": "쓰는 모습"}],
				 "cards": [{"index": 1, "photo": "p1"},
				           {"index": 2, "photo": "p3"},
				           {"index": 3, "photo": "p2"},
				           {"index": 5, "photo": "p9"},
				           {"index": 7, "photo": "p3"}]}
				""");
		PhotoPlan plan = planner(llm).plan(Samples.productIntro(), photos);

		assertThat(plan.byAi()).isTrue();
		// 2번(고민) 카드는 사진 없는 카드, 3번은 흐린 사진, 5번은 없는 사진 → 모두 무시
		assertThat(plan.cards()).containsOnlyKeys(1, 7);
		assertThat(plan.cards().get(1)).isEqualTo(front.asset().id());
		assertThat(plan.cards().get(7)).isEqualTo(scene.asset().id());
		assertThat(plan.excluded()).singleElement().satisfies(e -> {
			assertThat(e.name()).isEqualTo("흔들림.jpg");
			assertThat(e.reason()).isEqualTo("흔들려서 흐림");
		});
		assertThat(plan.usage()).isNotNull();

		// AI에는 사진을 실제로 보낸다 (작게 줄여서)
		var call = llm.calls.getFirst();
		assertThat(call.images()).hasSize(3).allSatisfy(i -> assertThat(i.contentType()).isEqualTo("image/jpeg"));
		assertThat(call.user()).contains("1. 표지 (사진 가능) [p1로 정해짐]", "2. 고민 (사진 없음)", "p2: 자동 분류 제품 전체");
	}

	/** 실제 광고에서 발견: 대표 사진 한 장을 표지와 제품 등장에 같이 썼다. 한 사진은 앞 카드에만. */
	@Test
	void samePhotoIsUsedOnlyOnTheFirstCard() {
		var llm = new ScriptedLlmClient().on(Stage.PHOTO, """
				{"cards": [{"index": 3, "photo": "p1"}, {"index": 1, "photo": "p1"}, {"index": 4, "photo": "p3"}]}
				""");
		PhotoPlan plan = planner(llm).plan(Samples.productIntro(), photos);
		assertThat(plan.cards()).containsOnlyKeys(1, 4);
		assertThat(plan.cards().get(1)).isEqualTo(front.asset().id());
	}

	@Test
	void infoTemplateTakesPhotosOnlyOnCoverAndBridge() {
		var llm = new ScriptedLlmClient().on(Stage.PHOTO, """
				{"photos": [], "cards": [{"index": 1, "photo": "p1"}, {"index": 2, "photo": "p3"}, {"index": 6, "photo": "p2"}]}
				""");
		PhotoPlan plan = planner(llm).plan(Samples.info(), photos);
		assertThat(plan.cards()).containsOnlyKeys(1, 6);
		assertThat(llm.calls.getFirst().user()).contains("2. 지식 (사진 없음)");
	}

	@Test
	void fallsBackToPhotoKindsWhenAiFails() {
		var llm = new ScriptedLlmClient(); // 준비된 답 없음 → 호출 실패
		PhotoPlan plan = planner(llm).plan(Samples.productIntro(), photos);
		assertThat(plan.byAi()).isFalse();
		// 대표 사진은 표지·제품 등장에 돌아가며, 사용 장면은 장점(5)·사용법(7)에
		assertThat(plan.cards().get(1)).isEqualTo(front.asset().id());
		assertThat(plan.cards().get(3)).isEqualTo(blurry.asset().id());
		assertThat(plan.cards().get(5)).isEqualTo(scene.asset().id());
		assertThat(plan.cards().get(7)).isEqualTo(scene.asset().id());
		assertThat(plan.cards()).doesNotContainKeys(4, 6); // 디테일 사진 없음
	}

	@Test
	void fallsBackWhenAiAnswerIsNotUsable() {
		var llm = new ScriptedLlmClient().on(Stage.PHOTO, "사진을 볼 수 없습니다");
		assertThat(planner(llm).plan(Samples.productIntro(), photos).byAi()).isFalse();
		var empty = new ScriptedLlmClient().on(Stage.PHOTO, "{}");
		assertThat(planner(empty).plan(Samples.productIntro(), photos).byAi()).isFalse();
	}

	/** 실제 광고에서 발견: 앱 광고의 화면 캡처를 '제품 사진이 아님'으로 전부 빼서 사진 없는 광고가 됐다 */
	@Test
	void appAdsTellTheAiThatScreenshotsAreTheProduct() {
		var llm = new ScriptedLlmClient().on(Stage.PHOTO, "{\"photos\": [], \"cards\": [{\"index\": 1, \"photo\": \"p1\"}]}");
		var c = Samples.productIntro();
		var appAd = new app.adcheck.ad.domain.CopyResult(app.adcheck.ad.domain.TemplateType.APP_SHOWCASE, c.cards(), c.caption(), c.hashtags());
		planner(llm).plan(appAd, photos);
		assertThat(llm.calls.getFirst().user()).contains("프로그램·앱·서비스", "화면 캡처가 제품 사진");
		// 다른 광고에는 붙이지 않는다
		var other = new ScriptedLlmClient().on(Stage.PHOTO, "{\"photos\": [], \"cards\": []}");
		planner(other).plan(Samples.productIntro(), photos);
		assertThat(other.calls.getFirst().user()).doesNotContain("프로그램·앱·서비스");
	}

	@Test
	void noPhotosMeansNoCallAndNoPhotos() {
		var llm = new ScriptedLlmClient();
		assertThat(planner(llm).plan(Samples.productIntro(), List.of()).cards()).isEmpty();
		assertThat(llm.calls).isEmpty();
	}


	@Test
	void failedPickStillLeavesItsUsageRowsWhenFallingBackToKinds() {
		app.adcheck.platform.ai.LlmClient refusing = call -> {
			throw new app.adcheck.platform.ai.LlmException(app.adcheck.platform.ai.LlmException.Kind.REFUSED, "거절",
					new java.math.BigDecimal("0.01")).withUsages(List.of(
							new app.adcheck.shared.domain.ai.LlmUsage(Stage.PHOTO, "failed:a", 0, 0, null, 5),
							new app.adcheck.shared.domain.ai.LlmUsage(Stage.PHOTO, "failed:b", 0, 0, new java.math.BigDecimal("0.01"), 5)));
		};
		var usages = new java.util.ArrayList<app.adcheck.shared.domain.ai.LlmUsage>();
		var plan = new PhotoPlanner(new app.adcheck.ad.adapter.out.ai.PromptPhotoPicker(refusing, new PromptAssembler(), mapper))
				.plan(Samples.productIntro(), photos, app.adcheck.shared.domain.PhotoUse.AUTO, null, usages);
		assertThat(plan.byAi()).isFalse();
		assertThat(usages).extracting(app.adcheck.shared.domain.ai.LlmUsage::model).containsExactly("failed:a", "failed:b");
	}

	@Test
	void unusableAnswerIsStillRecorded() {
		var llm = new ScriptedLlmClient().on(Stage.PHOTO, "{}");
		var usages = new java.util.ArrayList<app.adcheck.shared.domain.ai.LlmUsage>();
		assertThat(planner(llm).plan(Samples.productIntro(), photos, app.adcheck.shared.domain.PhotoUse.AUTO, null, usages).byAi()).isFalse();
		assertThat(usages).singleElement().extracting(app.adcheck.shared.domain.ai.LlmUsage::stage).isEqualTo(Stage.PHOTO);
	}

	private PhotoPlanner planner(ScriptedLlmClient llm) {
		return new PhotoPlanner(new app.adcheck.ad.adapter.out.ai.PromptPhotoPicker(llm, new PromptAssembler(), mapper));
	}

	@Test
	void useAllFillsEmptyCardsWithLeftoverPhotosEvenExcludedOnes() {
		var copy = Samples.productIntro();
		var photos = java.util.List.of(photo(AdPhoto.Kind.PRODUCT, "a.jpg"), photo(AdPhoto.Kind.SCENE, "b.jpg"),
				photo(AdPhoto.Kind.DETAIL, "c.jpg"), photo(AdPhoto.Kind.DETAIL, "d.jpg"));
		// AI는 표지에 a만 쓰고 d는 못 쓴다고 했다
		var ai = new PhotoPlan(java.util.Map.of(1, photos.get(0).asset().id()),
				java.util.List.of(new PhotoPlan.Excluded(photos.get(3).asset().id(), "d.jpg", "흐림")), true, null);
		var all = new PhotoSelection(copy, photos.stream().map(PhotoPlanner.Photo::asset).toList()).useAll(ai, null);
		assertThat(all.cards().values()).containsExactlyInAnyOrderElementsOf(photos.stream().map(p -> p.asset().id()).toList());
		assertThat(all.excluded()).isEmpty();
		// 구매 안내 카드에는 넣지 않는다
		assertThat(all.cards()).doesNotContainKey(copy.cards().getLast().index());
	}

	@Test
	void cardCountDoesNotGrowToUseSparePhotos() {
		var t = app.adcheck.ad.domain.TemplateType.FASHION_LOOK;
		int n = CardCount.toFitPhotos(t, t.cards().size(), 8).value();
		assertThat(n).isEqualTo(t.cards().size());
		assertThat(CardCount.toFitPhotos(t, t.cards().size(), 2).value()).isEqualTo(t.cards().size());
		assertThat(CardCount.toFitPhotos(t, t.cards().size(), 50).value()).isEqualTo(t.cards().size());
	}

	@Test
	void lookbookFillsEveryContentCardEvenWithOnlyOnePhotoKind() {
		var copy = Samples.fashionLook();
		for (var use : app.adcheck.shared.domain.PhotoUse.values()) {
			var llm = new ScriptedLlmClient().on(Stage.PHOTO, "{\"cards\":[{\"index\":1,\"photo\":\"p1\"}]}");
			var plan = planner(llm).plan(copy, List.of(front, blurry), use);
			assertThat(plan.cards()).containsKeys(1, 2, 3, 4, 5);
			assertThat(plan.cards().values()).allMatch(id -> id.equals(front.asset().id()) || id.equals(blurry.asset().id()));
		}
	}

	/** 실제 광고에서 발견: 니트 네 장 중 두 장만 반복하고 슬랙스 카드에도 니트를 썼다. */
	@Test
	void groupedAiPlanUsesEveryProductPhotoBeforeRepeatingAndLeavesMissingProductEmpty() {
		var copy = groupedCopy();
		var available = List.of(front, blurry, scene, photo(AdPhoto.Kind.DETAIL, "짜임.jpg"));
		var ai = new PhotoPlan(java.util.Map.of(1, front.asset().id(), 2, front.asset().id(),
				3, front.asset().id(), 5, front.asset().id()), List.of(), true, null);
		var plan = new PhotoPlanner((c, p) -> ai).plan(copy, available);
		assertThat(plan.cards()).containsOnlyKeys(1, 2, 3, 4);
		assertThat(plan.cards().values()).containsExactlyInAnyOrderElementsOf(available.stream().map(p -> p.asset().id()).toList());
		assertThat(plan.byAi()).isTrue();
	}

	@Test
	void groupedFallbackUsesUnusedPhotosAcrossKindsAndRepeatsOnlyAfterExhaustion() {
		var copy = groupedCopy();
		var available = List.of(front, scene, photo(AdPhoto.Kind.DETAIL, "짜임.jpg"));
		var plan = new PhotoPlanner((c, p) -> null).plan(copy, available);
		assertThat(List.of(plan.cards().get(1), plan.cards().get(2), plan.cards().get(3)))
				.containsExactlyInAnyOrderElementsOf(available.stream().map(p -> p.asset().id()).toList());
		assertThat(plan.cards().get(4)).isIn(available.stream().map(p -> p.asset().id()).toList());
		assertThat(plan.cards()).doesNotContainKeys(5, 6, 7);
	}

	@Test
	void groupedAiExclusionsStayExcludedButAllOptionUsesThem() {
		var ai = new PhotoPlan(java.util.Map.of(1, front.asset().id()),
				List.of(new PhotoPlan.Excluded(blurry.asset().id(), "흔들림.jpg", "흐림")), true, null);
		var planner = new PhotoPlanner((c, p) -> ai);
		assertThat(planner.plan(groupedCopy(), photos).cards().values()).doesNotContain(blurry.asset().id());
		var all = planner.plan(groupedCopy(), photos, app.adcheck.shared.domain.PhotoUse.ALL);
		assertThat(all.cards().values()).contains(front.asset().id(), blurry.asset().id(), scene.asset().id());
		assertThat(all.cards()).doesNotContainKeys(5, 6, 7);
		assertThat(all.excluded()).isEmpty();
	}

	@Test
	void groupedProductsRotateTheirOwnPhotosIndependently() {
		var secondId = groupedCopy().subject().productIds().get(1);
		var asset = new AdPhoto(UUID.randomUUID(), Samples.BRAND_ID, secondId, AdPhoto.Kind.PRODUCT,
				"x/슬랙스.jpg", "image/jpeg", "슬랙스.jpg");
		var second = new PhotoPlanner.Photo(asset, front.bytes());
		var plan = new PhotoSelection(groupedCopy(), List.of(front.asset(), scene.asset(), second.asset())).byKind(null);
		assertThat(plan.cards().get(1)).isEqualTo(front.asset().id());
		assertThat(plan.cards().get(2)).isEqualTo(scene.asset().id());
		assertThat(plan.cards().get(5)).isEqualTo(second.asset().id());
		assertThat(plan.cards().get(6)).isEqualTo(second.asset().id());
		assertThat(plan.cards().get(7)).isEqualTo(second.asset().id());
	}

	/** 맨 앞 사진이 대표(10/21): AI가 다른 사진을 표지로 골라도 표지는 맨 앞 사진, 그 사진이 있던 카드와 자리를 바꾼다 */
	@Test
	void coverIsAlwaysTheFirstPhotoEvenWhenAiPicksAnother() {
		var llm = new ScriptedLlmClient().on(Stage.PHOTO, """
				{"cards": [{"index": 1, "photo": "p2"}, {"index": 5, "photo": "p1"}]}
				""");
		PhotoPlan plan = planner(llm).plan(Samples.productIntro(), List.of(scene, front, blurry));
		assertThat(plan.cards()).containsEntry(1, scene.asset().id()).containsEntry(5, front.asset().id());
		assertThat(llm.calls.getFirst().user()).contains("1. 표지 (사진 가능) [p1로 정해짐]", "## 표지");
	}

	@Test
	void firstPhotoIsTheCoverEvenIfAiExcludedIt() {
		var llm = new ScriptedLlmClient().on(Stage.PHOTO, """
				{"photos": [{"id": "p1", "usable": false, "reason": "어두움"}],
				 "cards": [{"index": 1, "photo": "p2"}, {"index": 5, "photo": "p3"}]}
				""");
		PhotoPlan plan = planner(llm).plan(Samples.productIntro(), List.of(scene, front, blurry));
		assertThat(plan.cards()).containsEntry(1, scene.asset().id()).containsEntry(5, blurry.asset().id());
		// 사용자가 맨 앞에 둔 사진은 AI가 뺐어도 표지에 쓰고, 뺀 사진 목록에서 지운다
		assertThat(plan.excluded()).isEmpty();
	}

	@Test
	void fallbackAlsoPutsTheFirstPhotoOnTheCover() {
		PhotoPlan plan = planner(new ScriptedLlmClient()).plan(Samples.productIntro(), List.of(scene, front, blurry));
		assertThat(plan.byAi()).isFalse();
		assertThat(plan.cards().get(1)).isEqualTo(scene.asset().id());
		// 종류 규칙으로 표지에 가려던 제품 사진은 맨 앞 사진이 있던 카드로
		assertThat(plan.cards().get(5)).isEqualTo(front.asset().id());
	}

	final PhotoPlanner.Photo detail = photo(AdPhoto.Kind.DETAIL, "질감.jpg");
	final PhotoPlanner.Photo scene2 = photo(AdPhoto.Kind.SCENE, "산책.jpg");
	final PhotoPlanner.Photo detail2 = photo(AdPhoto.Kind.DETAIL, "라벨.jpg");

	/** 혼합형도 AI가 카드 글에 맞는 사진을 고른다 (10/21). 표지는 맨 앞, 한 사진은 한 번, 장면 카드는 사용 장면 사진만 */
	@Test
	void mixedAsksAiAndKeepsMixedRules() {
		var copy = mixedCopy();
		var llm = new ScriptedLlmClient().on(Stage.PHOTO, """
				{"cards": [{"index": 1, "photo": "p3"}, {"index": 2, "photo": "p2"}, {"index": 3, "photo": "p2"},
				           {"index": 4, "photo": "p1"}, {"index": 5, "photo": "p4"}]}
				""");
		var photos = List.of(front, detail, scene, scene2, detail2);
		PhotoPlan plan = planner(llm).plan(copy, photos, app.adcheck.shared.domain.PhotoUse.ALL);
		assertThat(llm.count(Stage.PHOTO)).isEqualTo(1);
		assertThat(plan.byAi()).isTrue();
		// 표지는 맨 앞 사진, AI가 표지에 고른 장면 사진은 장면 카드(4)로 옮겨진다. 3번은 2번과 같은 사진이라 비운다
		assertThat(plan.cards()).containsEntry(1, front.asset().id()).containsEntry(2, detail.asset().id())
				.containsEntry(4, scene.asset().id()).containsEntry(5, scene2.asset().id()).doesNotContainKey(3);
		assertThat(plan.cards().values()).doesNotHaveDuplicates();
		String prompt = llm.calls.getFirst().user();
		assertThat(prompt).contains("4. 생활 장면 (사진 가능) [SCENE 사진만]", "## 혼합형");
		// 사진 교체도 같은 규칙: 장면 카드에는 장면 사진만, 이미 쓴 사진은 다른 카드에 못 쓴다
		assertThat(plan.replaceable(copy, 4, detail2.asset())).isFalse();
		assertThat(plan.replaceable(copy, 3, detail2.asset())).isTrue();
		assertThat(plan.replaceable(copy, 3, front.asset())).isFalse();
	}

	@Test
	void mixedAiPutsOnlyScenePhotosOnTheSceneCard() {
		var llm = new ScriptedLlmClient().on(Stage.PHOTO, """
				{"cards": [{"index": 4, "photo": "p2"}]}
				""");
		PhotoPlan plan = planner(llm).plan(mixedCopy(), List.of(front, detail, scene));
		// 디테일 사진은 장면 카드에 못 쓰고, 안 쓴 장면 사진으로 채운다
		assertThat(plan.cards()).containsEntry(1, front.asset().id()).containsEntry(4, scene.asset().id());
		assertThat(plan.cards().values()).doesNotContain(detail.asset().id());
	}

	@Test
	void mixedFallsBackToKindRulesWithTheFirstPhotoOnTheCover() {
		var llm = new ScriptedLlmClient();
		PhotoPlan plan = planner(llm).plan(mixedCopy(), List.of(scene, front, detail, scene2));
		assertThat(llm.count(Stage.PHOTO)).isEqualTo(1);
		assertThat(plan.byAi()).isFalse();
		assertThat(plan.cards().get(1)).isEqualTo(scene.asset().id());
		assertThat(plan.cards().get(4)).isEqualTo(scene2.asset().id());
		assertThat(plan.cards().values()).doesNotHaveDuplicates();
	}

	/** 표지 → 특징 2 → 생활 장면 → 구매 안내 */
	private static app.adcheck.ad.domain.CopyResult mixedCopy() {
		var specs = app.adcheck.ad.domain.MixedFlow.specs(2, true, false, false, null, null);
		var cards = java.util.stream.IntStream.range(0, specs.size()).mapToObj(i -> new app.adcheck.ad.domain.CardCopy(i + 1,
				specs.get(i).role(), specs.get(i).photoKind(), List.of())).toList();
		return new app.adcheck.ad.domain.CopyResult(app.adcheck.ad.domain.TemplateType.MIXED, cards, "캡션", List.of());
	}

	private static app.adcheck.ad.domain.CopyResult groupedCopy() {
		var copy = Samples.productIntro();
		var subject = new app.adcheck.ad.domain.AdSubject(app.adcheck.ad.domain.AdSubject.Mode.PRODUCTS,
				null, null, List.of(Samples.PRODUCT_ID, new UUID(0, 2)), List.of());
		return new app.adcheck.ad.domain.CopyResult(copy.template(), copy.cards(), copy.caption(), copy.hashtags(), List.of(), subject);
	}

	private static PhotoPlanner.Photo photo(AdPhoto.Kind kind, String name) {
		var asset = new AdPhoto(UUID.randomUUID(), Samples.BRAND_ID, Samples.PRODUCT_ID, kind, "x/" + name, "image/jpeg", name);
		return new PhotoPlanner.Photo(asset, Samples.photo(Color.LIGHT_GRAY, Color.DARK_GRAY));
	}
}
