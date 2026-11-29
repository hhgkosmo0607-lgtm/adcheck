package app.adcheck.ad.application.paint;

import java.util.List;
import java.util.function.Consumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import app.adcheck.ad.application.port.CardPainter;
import app.adcheck.ad.application.port.DesignerAi;
import app.adcheck.ad.application.port.RenderException;
import app.adcheck.ad.domain.Brief;
import app.adcheck.ad.domain.JobStage;
import app.adcheck.ad.domain.context.AdContext;
import app.adcheck.ad.domain.render.CardDesign;
import app.adcheck.ad.domain.render.RenderInput;
import app.adcheck.shared.domain.ai.LlmUsage;

/**
 * 카드 이미지 만들기: AI 디자인 → 그리기·검사 → 걸린 카드만 고쳐 한 번 더 → 그래도 안 되면 기본 틀(card.css).
 * 이미 디자인이 있으면(문장 고치기·되돌리기) 그 디자인으로 그려 모양을 유지한다.
 */
public class CardMaker {

	private static final Logger log = LoggerFactory.getLogger(CardMaker.class);

	/** AI 디자인을 검사에 걸려 고치는 최대 횟수 */
	static final int MAX_FIXES = 1;

	private final CardPainter renderer;
	private final DesignerAi designer;
	private final boolean aiDesign;

	public CardMaker(CardPainter renderer, DesignerAi designer, boolean aiDesign) {
		this.renderer = renderer;
		this.designer = designer;
		this.aiDesign = aiDesign;
	}

	/** @param design 그린 디자인. 기본 틀로 그렸으면 null */
	public record Made(List<byte[]> jpegs, CardDesign design) {
	}

	/**
	 * @param reuse 이전 버전의 디자인 (없으면 새로 짠다)
	 * @throws RenderException 기본 틀로도 그리지 못했을 때
	 */
	public Made make(RenderInput in, Brief brief, AdContext ctx, CardDesign reuse, List<LlmUsage> usages) {
		return make(in, brief, ctx, reuse, usages, stage -> {
		});
	}

	/** @param progress 화면에 보일 단계 (디자인 → 렌더링). 제작 작업이 진행 상황을 알릴 때 쓴다 */
	public Made make(RenderInput in, Brief brief, AdContext ctx, CardDesign reuse, List<LlmUsage> usages,
			Consumer<JobStage> progress) {
		if (in.options().creativeChoice() != null && in.cardPhotos().isEmpty())
			throw new RenderException("고른 예시에 쓸 수 있는 사진이 없습니다. 제품 사진과 사용 장면을 확인해주세요");
		// 분위기(CardStyle)는 AI 디자인에 참고로 넘긴다. AI 디자인을 쓰지 못할 때만 분위기 기본 틀로 그린다
		if (!aiDesign || !brief.template().aiDesign()) {
			progress.accept(JobStage.RENDER);
			return new Made(renderer.render(in), null);
		}
		if (reuse == null) progress.accept(JobStage.DESIGN);
		CardDesign design = reuse != null ? reuse : designer.design(brief, ctx, in, usages);
		progress.accept(JobStage.RENDER);
		for (int attempt = 0; design != null; attempt++) {
			CardPainter.Designed out;
			try {
				out = renderer.renderDesigned(in, design);
			} catch (RenderException e) {
				throw e;
			} catch (RuntimeException e) {
				// AI가 쓴 페이지가 브라우저에서 깨지는 경우 (기본 틀로)
				log.warn("AI 디자인을 그리다 실패했습니다: {}", e.getMessage());
				break;
			}
			if (out.ok()) return new Made(out.jpegs(), design);
			log.info("AI 디자인 검사에 걸림 (시도 {}): {}", attempt + 1, out.problems());
			if (attempt >= MAX_FIXES) break;
			design = designer.fix(brief, ctx, in, design, out.problems(), usages);
		}
		log.info("AI 디자인을 쓰지 못해 기본 틀로 그립니다");
		return new Made(renderer.render(in), null);
	}
}
