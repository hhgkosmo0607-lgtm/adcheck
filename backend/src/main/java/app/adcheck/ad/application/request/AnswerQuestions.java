package app.adcheck.ad.application.request;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;

import app.adcheck.ad.application.port.AdRequestStore;
import app.adcheck.ad.application.port.CatalogReader;
import app.adcheck.ad.application.port.CatalogWriter;
import app.adcheck.ad.domain.AdRequest;
import app.adcheck.ad.domain.BriefDraft;
import app.adcheck.ad.domain.BriefField;
import app.adcheck.ad.domain.brief.BriefResolver;
import app.adcheck.ad.domain.context.AdContext;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.error.BadRequestException;
import app.adcheck.shared.domain.error.ConflictException;
import app.adcheck.shared.domain.error.NotFoundException;

/** 되묻기 답으로 브리프를 완성한다. */
public class AnswerQuestions {
	private final AdRequestStore requests;
	private final CatalogReader catalog;
	private final CatalogWriter catalogWriter;
	private final SubmitAd submission;

	public AnswerQuestions(AdRequestStore requests, CatalogReader catalog, CatalogWriter catalogWriter, SubmitAd submission) {
		this.requests = requests;
		this.catalog = catalog;
		this.catalogWriter = catalogWriter;
		this.submission = submission;
	}

	public void answer(UserId user, UUID requestId, Map<BriefField, String> answers) {
		AdRequest req = requests.find(user, requestId).orElseThrow(() -> new NotFoundException("요청"));
		if (req.phase() != AdRequest.Phase.NEEDS_INPUT) throw new ConflictException("이미 제작에 들어간 요청입니다");
		BriefDraft draft = req.brief();
		if (draft.productId() == null && draft.subject() == null) throw new ConflictException("제품이 없는 예전 요청입니다. 광고 제작에서 다시 만들어주세요");
		Map<BriefField, String> rest = new EnumMap<>(BriefField.class);
		rest.putAll(answers);
		rest.remove(BriefField.BRAND); // 브랜드는 제품에서 정해진다

		AdContext ctx = catalog.context(user, draft.brandId(), draft.productId(), draft.subject()).onlyFacts(draft.factCodes());
		String evidence = rest.remove(BriefField.EVIDENCE);
		try {
			draft = BriefResolver.applyAnswers(draft, rest, ctx);
		} catch (IllegalArgumentException e) {
			throw new BadRequestException("선택한 값을 확인해주세요: " + e.getMessage());
		}
		if (evidence != null && !evidence.isBlank()) {
			if (draft.keyFactId() == null) throw new BadRequestException("강조할 장점을 먼저 골라주세요");
			if (draft.subject() != null) throw new BadRequestException("제작 화면에서 제품별 근거를 고친 뒤 다시 요청해주세요");
			catalogWriter.setFactEvidence(user, draft.productId(), draft.keyFactId(), evidence.strip());
			ctx = catalog.context(user, draft.brandId(), draft.productId(), draft.subject()).onlyFacts(draft.factCodes());
		}
		draft = BriefResolver.resolve(draft, ctx, LocalDate.now(ZoneId.of("Asia/Seoul")));
		requests.update(user, requestId, draft, AdRequest.Phase.NEEDS_INPUT);
		submission.submitIfComplete(user, requestId, draft);
	}
}
