package app.briefly.ad.domain;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

import app.briefly.ad.domain.check.CopyRule;
import app.briefly.ad.domain.check.Problem;
import app.briefly.ad.domain.look.CreativeChoice;

/** 방향별 순서와 사진·칸 규격. 기존 제품별 카드 배정은 이동하지 않는다. */
public final class CardFlow {
	private CardFlow() { }

	public static List<CardSpec> apply(List<CardSpec> base, CreativeChoice choice, AdSubject subject) {
		if (choice == null || !choice.usesCardFlow()) return base;
		int middle = base.size() - 2;
		var roles = new ArrayList<CardRole>();
		switch (choice.direction()) {
			case PHOTO -> {
				require(middle >= 1, 3);
				roles.add(CardRole.PRODUCT);
				while (roles.size() < middle) roles.add(CardRole.BENEFIT);
			}
			case FEATURE, LIFESTYLE -> {
				require(middle >= 1, 3);
				while (roles.size() < middle - 1) roles.add(CardRole.BENEFIT);
				roles.add(choice.direction() == CreativeChoice.Direction.FEATURE ? CardRole.PRODUCT : CardRole.HOW_TO);
			}
			case REVIEW, OFFER -> {
				require(middle >= 1, 3);
				roles.add(choice.direction() == CreativeChoice.Direction.REVIEW ? CardRole.QUOTE : CardRole.TERMS);
				while (roles.size() < middle) roles.add(CardRole.BENEFIT);
			}
			case COMPARISON -> {
				int products = subject == null ? 0 : subject.productIds().size();
				if (products < 2) throw new IllegalArgumentException("비교할 제품을 두 개 이상 골라주세요");
				if (products > 7) throw new IllegalArgumentException("비교 기준과 제품별 카드를 10장 안에 넣으려면 제품을 7개 이하로 골라주세요");
				require(middle >= products + 1, products + 3);
				roles.add(CardRole.CRITERION);
				var seen = new HashSet<Integer>();
				for (int i = 3; i < base.size(); i++) {
					int owner = subject.productIndex(i, base.size());
					roles.add(seen.add(owner) ? CardRole.COMPARE : CardRole.BENEFIT);
				}
				require(seen.size() == products, products + 3);
				if (roles.getLast() == CardRole.BENEFIT) roles.set(middle - 1, CardRole.BRIDGE);
			}
		}
		var out = new ArrayList<CardSpec>();
		var cover = base.getFirst();
		out.add(new CardSpec(cover.role(), choice.direction() == CreativeChoice.Direction.LIFESTYLE ? PhotoKind.SCENE : PhotoKind.PRODUCT,
				cover.slots(), cover.allowGeneralKnowledge()));
		for (int i = 0; i < middle; i++) {
			CardRole role = roles.get(i);
			CardSpec original = base.get(i + 1);
			int title = original.slot("title").maxLength();
			int body = original.slot("body") == null ? base.stream().skip(1).limit(middle)
					.filter(c -> c.slot("body") != null).mapToInt(c -> c.slot("body").maxLength()).max().orElse(70)
					: original.slot("body").maxLength();
			// 원문·가격·기간은 나눠 쓰거나 줄일 수 없어 자료 길이만큼 확보한다.
			if (role == CardRole.QUOTE && choice.evidence() != null && choice.evidence().review() != null) body = Math.max(body, choice.evidence().review().quote().length());
			if (role == CardRole.TERMS && choice.evidence() != null && choice.evidence().offer() != null) body = Math.max(body,
					String.join(" / ", choice.evidence().offer().requiredText(true).subList(0, 3)).length());
			if (role == CardRole.CRITERION && choice.evidence() != null && choice.evidence().comparison() != null) body = Math.max(body,
					String.join(" / ", choice.evidence().comparison().requiredText()).length());
			out.add(new CardSpec(role, photo(choice, role, i), List.of(SlotSpec.title(title),
					role == CardRole.CRITERION ? SlotSpec.body(body) : SlotSpec.claimBody(body)), original.allowGeneralKnowledge()));
		}
		out.add(base.getLast());
		return List.copyOf(out);
	}

	public static List<Problem> validate(CopyResult copy, CreativeChoice choice) {
		if (choice == null || !choice.usesCardFlow() || choice.direction() != CreativeChoice.Direction.FEATURE) return List.of();
		var used = new HashSet<String>();
		var problems = new ArrayList<Problem>();
		for (var card : copy.cards()) {
			if (card.role() != CardRole.BENEFIT) continue;
			var current = new HashSet<String>();
			for (var slot : card.slots()) {
				for (String id : slot.factIds()) {
					if (used.contains(id)) problems.add(Problem.format(card.index(), slot.name(), CopyRule.FEATURE_REPEAT, "다른 장점 카드에서 쓰지 않은 사실 번호를 써주세요: " + id));
					current.add(id);
				}
			}
			used.addAll(current);
		}
		return problems;
	}

	private static PhotoKind photo(CreativeChoice choice, CardRole role, int index) {
		if (role == CardRole.QUOTE || role == CardRole.CRITERION) return null;
		return switch (choice.direction()) {
			case PHOTO -> index % 2 == 0 ? PhotoKind.SCENE : PhotoKind.DETAIL;
			case FEATURE -> role == CardRole.PRODUCT ? PhotoKind.PRODUCT : PhotoKind.DETAIL;
			case LIFESTYLE, REVIEW -> PhotoKind.SCENE;
			case COMPARISON, OFFER -> PhotoKind.PRODUCT;
		};
	}

	private static void require(boolean valid, int min) {
		if (!valid) throw new IllegalArgumentException("고른 광고 방향의 필수 카드를 넣으려면 " + min + "~10장이 필요해요");
	}
}
