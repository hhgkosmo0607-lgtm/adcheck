package app.adcheck.ad.adapter.out.ai;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import app.adcheck.ad.application.port.DesignerAi;
import tools.jackson.databind.json.JsonMapper;

import app.adcheck.ad.domain.Brief;
import app.adcheck.ad.domain.CardCopy;
import app.adcheck.ad.domain.CardRole;
import app.adcheck.ad.domain.CopyResult;
import app.adcheck.ad.domain.SlotCopy;
import app.adcheck.ad.domain.context.AdContext;
import app.adcheck.ad.domain.render.CardDesign;
import app.adcheck.ad.domain.render.RenderInput;
import app.adcheck.shared.domain.ai.LlmUsage;
import app.adcheck.platform.ai.LlmCall;
import app.adcheck.platform.ai.LlmClient;
import app.adcheck.platform.ai.LlmException;
import app.adcheck.platform.ai.LlmImage;
import app.adcheck.platform.image.ImageShrink;
import app.adcheck.platform.ai.LlmJson;
import app.adcheck.platform.ai.LlmResult;
import app.adcheck.ad.adapter.out.ai.PromptAssembler;
import app.adcheck.ad.adapter.out.render.CardRenderer;

/**
	* AI 카드 디자인: 광고 한 편의 카드마다 HTML·CSS를 짜게 한다. 문장은 넘겨서 크기를 가늠하게만 하고,
	* 실제 글자는 렌더러가 채운다. AI가 카드 사진을 직접 보고 글 놓을 자리를 고르게 사진도 함께 보낸다.
	* 답을 읽지 못하면 null (호출하는 쪽이 기본 틀로 그린다).
	*/
public class CardDesigner implements DesignerAi {

	private static final Logger log = LoggerFactory.getLogger(CardDesigner.class);

	private final LlmClient llm;
	private final PromptAssembler prompts;
	private final JsonMapper mapper;

	public CardDesigner(LlmClient llm, PromptAssembler prompts, JsonMapper mapper) {
		this.llm = llm;
		this.prompts = prompts;
		this.mapper = mapper;
	}

	private record DesignDto(String concept, String css, List<CardDto> cards) {
	}

	private record CardDto(Integer index, String html) {
	}

	public CardDesign design(Brief brief, AdContext ctx, RenderInput in, List<LlmUsage> usages) {
		return ask(brief, ctx, in, null, Map.of(), usages);
	}

	/** problems(카드 번호 → 고칠 점)가 있는 카드만 다시 짜서 이전 디자인에 합친다. 답을 읽지 못하면 null */
	public CardDesign fix(Brief brief, AdContext ctx, RenderInput in, CardDesign previous,
			Map<Integer, List<String>> problems, List<LlmUsage> usages) {
		CardDesign fixed = ask(brief, ctx, in, previous, problems, usages);
		return fixed == null ? null : previous.with(fixed);
	}

	private CardDesign ask(Brief brief, AdContext ctx, RenderInput in, CardDesign previous,
			Map<Integer, List<String>> problems, List<LlmUsage> usages) {
		List<LlmImage> images = new ArrayList<>();
		String cards = cards(in, images);
		List<String> feedback = new ArrayList<>();
		problems.forEach((card, list) -> list.forEach(p -> feedback.add(card + "번 카드: " + p)));
		String prev = previous == null ? null : mapper.writeValueAsString(previous);
		LlmCall call = prompts.design(brief, ctx, cards, prev, feedback, images);
		long started = System.nanoTime();
		LlmResult r;
		try {
			r = llm.complete(call);
		} catch (LlmException e) {
			// 답을 못 받아도 요금이 나갈 수 있으므로 (거절·잘림) 실패한 호출도 한 줄 남긴다
			usages.add(e.usage(call.stage(), (System.nanoTime() - started) / 1_000_000));
			log.warn("카드 디자인을 받지 못했습니다 ({}): 기본 틀로 그립니다", e.getMessage());
			return null;
		}
		usages.add(r.usage());
		try {
			DesignDto dto = LlmJson.parse(mapper, r.text(), DesignDto.class);
			if (dto.cards() == null || dto.cards().isEmpty()) return null;
			List<CardDesign.Card> out = new ArrayList<>();
			for (CardDto c : dto.cards()) {
				if (c.index() != null && c.html() != null && !c.html().isBlank()) out.add(new CardDesign.Card(c.index(), c.html()));
			}
			if (out.isEmpty()) return null;
			return new CardDesign(dto.concept(), dto.css() == null ? "" : dto.css(), out);
		} catch (LlmException e) {
			log.warn("카드 디자인을 읽지 못했습니다 ({}): 기본 틀로 그립니다", e.getMessage());
			return null;
		}
	}

	/** 카드별 역할·문장(글자 수)·사진 정보·채울 자리. 사진은 images에 카드 순서대로 넣는다 */
	static String cards(RenderInput in, List<LlmImage> images) {
		CopyResult copy = in.copy();
		var s = new StringBuilder();
		Map<CardRole, Integer> ordinals = new HashMap<>();
		int total = copy.cards().size();
		for (CardCopy card : copy.cards()) {
			int ordinal = ordinals.merge(card.role(), 1, Integer::sum);
			s.append(card.index()).append(". ").append(card.role().name()).append(" (").append(card.role().label()).append(")\n");
			RenderInput.Image photo = in.cardPhotos().get(card.index());
			if (photo == null) {
				s.append("   사진: 없음\n");
			} else {
				images.add(ImageShrink.shrink(photo.bytes(), photo.contentType()));
				int[] size = size(photo.bytes());
				s.append("   사진: ").append(in.screens() ? "화면 캡처"
						: in.options().cutout(card.index()) ? "누끼(배경을 지운 투명 PNG 제품 사진)" : "있음");
				if (size != null) {
					s.append(", ").append(size[0] >= size[1] * 1.15 ? "가로" : size[1] >= size[0] * 1.15 ? "세로" : "정사각형에 가까움")
							.append(' ').append(size[0]).append('×').append(size[1]);
				}
				s.append(" (첨부 ").append(images.size()).append("번째 사진)\n");
			}
			for (SlotCopy slot : card.slots()) {
				if (slot.text() == null || slot.text().isBlank()) continue;
				s.append("   칸 ").append(slot.name()).append(": \"").append(slot.text()).append("\" (")
						.append(slot.text().codePointCount(0, slot.text().length())).append("자)\n");
			}
			var fills = CardRenderer.fills(in.brand(), in.product(), card.index(), total, ordinal, card.role(),
					in.options().showPrice());
			s.append("   채울 자리: ");
			var parts = new ArrayList<String>();
			fills.forEach((k, v) -> parts.add(k + "(\"" + v + "\")"));
			s.append(String.join(", ", parts));
			if (card.role().carriesProduct() && fills.containsKey("product")) s.append(" — product·price는 반드시 넣는다");
			s.append('\n');
		}
		s.append("로고: ").append(in.logo() == null ? "없음" : "있음 (data-logo)").append('\n');
		s.append("표지 사진 배경 질감(data-backdrop): ").append(in.cardPhotos().isEmpty() || in.screens() ? "없음" : "있음");
		s.append("\n\n## 사용자가 고른 광고 옵션 (반드시 따른다)\n");
		s.append("글 배치: ").append(switch (in.options().textLayout()) {
			case OVERLAY -> "사진 위에 글 (사진을 크게 깔고 그 위에 글을 올린다. 그늘·글자 그림자로 읽히게, 글 상자에 색 면을 깔지 않는다)";
			case SEPARATE -> "사진과 글 따로 (사진 위에 글을 올리지 않는다. 사진 칸과 글 칸을 나누고, 글은 단색 면 위에)";
			case AUTO -> "자동 (사진을 크게 깔고 글은 사진 위에. 글 상자에 색 면을 깔지 않는다)";
		}).append('\n');
		s.append("가격: ").append(in.options().showPrice() ? "구매 안내 카드에 넣는다" : "넣지 않는다 (price 자리를 만들지 않는다)").append('\n');
		if (!in.options().cutoutCards().isEmpty()) {
			s.append("누끼 사진 카드: ").append(in.options().cutoutCards().stream().sorted().map(String::valueOf)
					.collect(java.util.stream.Collectors.joining(", "))).append("번 (단색·그라데이션 배경 위에 제품을 통째로 올린다)\n");
		}
		return s.toString();
	}

	private static int[] size(byte[] bytes) {
		try {
			BufferedImage img = ImageIO.read(new ByteArrayInputStream(bytes));
			return img == null ? null : new int[] { img.getWidth(), img.getHeight() };
		} catch (IOException e) {
			return null;
		}
	}
}
