package app.adcheck.ad.domain;

import java.util.List;
import java.util.UUID;

import app.adcheck.ad.domain.look.Look;

/**
 * 브리프 (규격 1). 모든 항목이 채워진 상태. 제작은 이 값만 보고 한다.
 *
 * @param productId 광고할 제품. 장점(사실 목록)과 사진은 제품에서 가져온다.
 *
 * @param keyFactId 핵심 메시지가 나온 사실 번호
 * @param evidence  핵심 메시지의 근거가 되는 사실 번호들 (keyFactId 포함)
 * @param target    이번 광고의 대상. 빈 입력은 누구나, null인 예전 요청은 저장된 기본값
 * @param tone      null이면 브랜드 기본값
 * @param look      이번 광고의 색·존댓말·이모지 (비어 있으면 알아서)
 * @param genre     광고 장르 (null이면 생활용품·잡화). 카피 지시문과 카드 틀을 정한다
 * @param cardCount 카드 장수 (null이면 틀이 본래 가진 장수). 틀의 최소~10장
 * @param factCodes 셀러가 고른 사실 번호 (만들기 화면의 "넣을 사실"). 비었으면 확정 사실을 모두 쓴다
 * @param droppedFacts 혼합형에서 자동 검사를 끝내 통과하지 못해 뺀 특징 카드의 사실 번호. 저장하지 않고 결과 문안에서 다시 구한다 ({@link #fitTo})
 */
public record Brief(
		UUID brandId,
		UUID productId,
		Goal goal,
		TemplateType template,
		String keyMessage,
		String keyFactId,
		List<String> evidence,
		String target,
		String tone,
		List<String> notes,
		Look look,
		Genre genre,
		Integer cardCount,
		AdSubject subject,
		MixedLayout mixedLayout,
		List<String> droppedFacts,
		CardAdjustment adjustment,
		List<String> factCodes) {

	public Brief {
		genre = Genre.orDefault(genre);
		// 혼합형은 null이면 자료가 허락하는 전체 장수(MixedFlow)
		if (cardCount == null && template != null && !template.fixedCardFlow()) cardCount = template.cards().size();
		evidence = evidence == null ? List.of() : List.copyOf(evidence);
		notes = notes == null ? List.of() : List.copyOf(notes);
		droppedFacts = droppedFacts == null ? List.of() : List.copyOf(droppedFacts);
		factCodes = factCodes == null ? List.of() : List.copyOf(factCodes);
		look = look == null ? Look.NONE : look;
		if (look.creativeChoice() != null && look.creativeChoice().usesCardFlow() && template != null)
			CardFlow.apply(subject == null ? template.cards(cardCount) : subject.specs(template, cardCount), look.creativeChoice(), subject);
	}

	/** 제품 사진만 배경을 지울 수 있다. */
	public boolean usesCutout() {
		return look.cutoutOrDefault() && genre.allowsCutout();
	}

	/** 화면에서 비워 보낸 대상. 항목을 보내지 않은 기존 요청(null)은 기본값 경로를 유지한다. */
	public static String requestTarget(String value) {
		return value == null ? null : value.isBlank() ? "특정 대상 없음 — 이 제품을 살 만한 누구나" : value.strip();
	}

	/** 이번 광고 대상을 우선하고, 대상이 없는 예전 브리프만 저장된 기본값을 쓴다. */
	public String targetDisplay(String savedTarget) {
		if (target != null && !target.isBlank()) return target;
		return savedTarget != null && !savedTarget.isBlank() ? savedTarget : "지정 없음";
	}

	/** 지정한 말투가 없으면 본문 다수의 말투를 따른다. */
	public String preferredRegister(String majority) {
		String value = tone == null ? "" : tone;
		if (value.contains("해요") || value.contains("친근")) return "해요체";
		if (value.contains("습니다") || value.contains("격식")) return "습니다체";
		if (value.contains("명사")) return "명사형";
		// 존댓말 광고 문장의 기본은 해요체 (전문적·차분함도 설명서체가 아니라 해요체로 맞춘다)
		return Boolean.TRUE.equals(look.honorific()) ? "해요체" : majority;
	}

	/** 뺀 특징 카드의 사실 번호만 바꾼 사본. */
	public Brief withDroppedFacts(List<String> value) {
		return new Brief(brandId, productId, goal, template, keyMessage, keyFactId, evidence, target, tone, notes, look, genre, cardCount,
				subject, mixedLayout, value, adjustment, factCodes);
	}

	/** 저장된 문안에 맞춘 브리프. 혼합형에서 특징 카드를 뺀 문안이면 그 카드를 뺀 규격이 된다. */
	public Brief fitTo(CopyResult copy) {
		return new MixedFlow(this).fitTo(copy);
	}

	/** 이 광고의 카드 규격 (장수에 맞춘 틀) */
	public List<CardSpec> specs() {
		if (template.fixedCardFlow()) return new MixedFlow(this).cardSpecs();
		return CardFlow.apply(subject == null ? template.cards(cardCount) : subject.specs(template, cardCount),
				look.creativeChoice(), subject);
	}
}
