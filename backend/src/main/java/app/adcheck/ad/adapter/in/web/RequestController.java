package app.adcheck.ad.adapter.in.web;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import app.adcheck.ad.adapter.in.web.RequestViews.CardView;
import app.adcheck.ad.adapter.in.web.RequestViews.ContentView;
import app.adcheck.ad.adapter.in.web.RequestViews.KnowledgeLine;
import app.adcheck.ad.adapter.in.web.RequestViews.RequestSummary;
import app.adcheck.ad.adapter.in.web.RequestViews.RequestView;
import app.adcheck.ad.application.query.AdQueries;
import app.adcheck.ad.application.request.AnswerQuestions;
import app.adcheck.ad.application.request.CreateAd;
import app.adcheck.ad.application.request.DeleteRequest;
import app.adcheck.ad.application.request.Regenerate;
import app.adcheck.ad.domain.AdRequest;
import app.adcheck.ad.domain.AdSubject;
import app.adcheck.ad.domain.BriefField;
import app.adcheck.ad.domain.CardCopy;
import app.adcheck.ad.domain.Content;
import app.adcheck.ad.domain.Genre;
import app.adcheck.ad.domain.Goal;
import app.adcheck.ad.domain.JobStage;
import app.adcheck.ad.domain.TemplateType;
import app.adcheck.ad.domain.look.Look;
import app.adcheck.platform.storage.SignedUrls;
import app.adcheck.shared.application.port.JobReader.Snapshot;
import app.adcheck.shared.domain.UserId;

@RestController
@RequestMapping("/api/requests")
public class RequestController {

	private final CreateAd createAd;
	private final AnswerQuestions answerQuestions;
	private final Regenerate regenerateAd;
	private final AdQueries queries;
	private final SignedUrls signedUrls;
	private final DeleteRequest deletion;

	public RequestController(CreateAd createAd, AnswerQuestions answerQuestions, Regenerate regenerateAd,
			AdQueries queries, SignedUrls signedUrls, DeleteRequest deletion) {
		this.createAd = createAd;
		this.answerQuestions = answerQuestions;
		this.regenerateAd = regenerateAd;
		this.queries = queries;
		this.signedUrls = signedUrls;
		this.deletion = deletion;
	}

	/**
	 * 새 광고. 제품만 필수다. 목적·구성·강조할 장점을 고르면 되묻기 없이 바로 만든다.
	 *
	 * @param text 요청 한 줄 (선택). 피할 것, 분위기 같은 참고 사항을 뽑는다.
	 */
	public record CreateRequest(UUID productId, @Size(max = 1000) String text, Goal goal,
			TemplateType template, @Size(max = 40) String keyFactId, @Size(max = 200) String target,
			@Size(max = 20) String tone, Look look, Genre genre,
			@Min(3) @Max(10) Integer cardCount, UUID brandId, AdSubject subject,
			/** 만들기 화면에서 고른 사실 번호 (선택). 비우면 확정 사실을 모두 쓴다 */
			@Size(max = 100) List<@Size(max = 40) String> factCodes) {
		public CreateRequest {
			// 사진만 구성은 입력 장수를 버리고 도메인에서 사진 수로 계산한다. 혼합형은 고른 장수를 도메인이 자료 범위로 검사한다.
			if (template != null && template.cardsForPhotos()) cardCount = null;
		}
	}

	public record AnswerRequest(@NotNull Map<BriefField, @Size(max = 300) String> answers) {
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	RequestView create(UserId user, @Valid @RequestBody CreateRequest body) {
		UUID id = createAd.create(user,
				new CreateAd.NewAd(body.productId(), body.text(), body.goal(), body.template(), body.keyFactId(),
						body.target(), body.tone(), body.look(), body.genre(), body.cardCount(), body.brandId(), body.subject(), body.factCodes()));
		return view(user, id);
	}

	@GetMapping
	List<RequestSummary> list(UserId user) {
		return queries.list(user).stream().map(row -> {
			var r = row.request();
			var c = row.latest();
			String thumb = c == null || c.cardPaths().isEmpty() ? null : signedUrls.url(c.cardPaths().getFirst(), Duration.ofHours(1));
			return new RequestSummary(r.id(), r.rawText(), r.brandId(), r.productId(), row.subjectName(), status(r, row.job()), row.published(), thumb, r.createdAt());
		}).toList();
	}

	@GetMapping("/{id}")
	RequestView get(UserId user, @PathVariable UUID id) {
		return view(user, id);
	}

	/** 버전 기록: 최신이 먼저 */
	/** 광고(요청)와 모든 버전·카드 그림을 지운다. 인스타 게시물은 그대로 둔다. 제작·게시 중이면 409 */
	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void deleteRequest(UserId user, @PathVariable UUID id) {
		deletion.delete(user, id);
	}

	@GetMapping("/{id}/versions")
	List<RequestViews.VersionSummary> versions(UserId user, @PathVariable UUID id) {
		return queries.versions(user, id).stream().map(row -> {
			var c = row.content();
			return new RequestViews.VersionSummary(c.id(), c.version(), c.origin(), c.note(),
				c.cardPaths().isEmpty() ? null : signedUrls.url(c.cardPaths().getFirst(), Duration.ofHours(1)), row.published(), c.createdAt());
		}).toList();
	}

	/** 이전 버전 보기 */
	@GetMapping("/{id}/versions/{version}")
	ContentView version(UserId user, @PathVariable UUID id, @PathVariable int version) {
		Content c = queries.version(user, id, version);
		return contentView(user, c);
	}

	@PostMapping("/{id}/answers")
	RequestView answer(UserId user, @PathVariable UUID id, @Valid @RequestBody AnswerRequest body) {
		answerQuestions.answer(user, id, body.answers());
		return view(user, id);
	}

	@PostMapping("/{id}/regenerate")
	RequestView regenerate(UserId user, @PathVariable UUID id) {
		regenerateAd.regenerate(user, id);
		return view(user, id);
	}

	private RequestView view(UserId user, UUID id) {
		var row = queries.get(user, id);
		var r = row.request();
		var job = row.job();
		ContentView content = row.latest() == null ? null : contentView(user, row.latest());
		return new RequestView(r.id(), r.rawText(), r.brandId(), r.productId(), row.subjectName(), status(r, job),
			job == null ? null : stage(job.stage()), job == null ? null : job.error(), RequestViews.BriefView.of(r.brief()), row.evidence(), content, r.createdAt());
	}

	/** 화면이 모르는 진행 단계는 비워 둔다. */
	static JobStage stage(String value) {
		if (value == null) return null;
		try {
			return JobStage.valueOf(value);
		} catch (IllegalArgumentException e) {
			return null;
		}
	}


	private static String status(AdRequest r, Snapshot job) {
		if (r.phase() == AdRequest.Phase.NEEDS_INPUT || job == null) return "NEEDS_INPUT";
		return job.status().name();
	}

	ContentView contentView(UserId user, Content c) {
		List<CardView> cards = new ArrayList<>();
		List<KnowledgeLine> knowledge = c.copy().knowledge().stream()
				.map(k -> new KnowledgeLine(k.cardIndex(), k.slot(), k.text())).toList();
		var specs = queries.specsFor(user, c);
		for (int i = 0; i < c.copy().cards().size(); i++) {
			CardCopy card = c.copy().cards().get(i);
			String url = i < c.cardPaths().size() ? signedUrls.url(c.cardPaths().get(i), Duration.ofHours(1)) : null;
			var spec = i < specs.size() ? specs.get(i) : null;
			Map<String, Integer> limits = new LinkedHashMap<>();
			if (spec != null) spec.slots().forEach(s -> limits.put(s.name(), s.maxLength()));
			UUID photoId = c.photoPlan() == null ? null : c.photoPlan().cards().get(card.index());
			cards.add(new CardView(card.index(), card.role(), url, photoId, card.slots(), limits));
		}
		var detail = queries.content(user, c);
		boolean latest = detail.latest();
		return new ContentView(c.id(), c.version(), latest, c.origin(), c.note(), cards, c.copy().caption(), c.copy().hashtags(),
				c.copy().coverOptions().stream().map(o -> new RequestViews.CoverOptionView(o.hook(), o.title(), o.subtitle())).toList(), knowledge,
				c.knowledgeConfirmed(), detail.reviews().stream().map(RequestViews.ReviewView::of).toList(), photoNote(c), c.totalCostUsd(), c.durationMs(), c.createdAt(), c.notices());
	}

	private static RequestViews.PhotoNote photoNote(Content c) {
		var p = c.photoPlan();
		if (p == null) return null;
		return new RequestViews.PhotoNote(p.byAi(), (int) p.cards().values().stream().distinct().count(), p.excluded());
	}
}
