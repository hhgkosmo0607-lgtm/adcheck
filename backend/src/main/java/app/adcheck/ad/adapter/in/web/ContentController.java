package app.adcheck.ad.adapter.in.web;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import app.adcheck.ad.adapter.ProblemJson;
import app.adcheck.ad.application.content.ConfirmKnowledge;
import app.adcheck.ad.application.content.EditCopy;
import app.adcheck.ad.application.content.EditResult;
import app.adcheck.ad.application.content.PhotoChoices;
import app.adcheck.ad.application.content.RestoreVersion;
import app.adcheck.ad.application.content.RewriteCard;
import app.adcheck.ad.application.content.Saved;
import app.adcheck.ad.application.content.SwapPhoto;
import app.adcheck.ad.application.port.AiFailure;
import app.adcheck.ad.application.port.RenderException;
import app.adcheck.ad.application.query.AdQueries;
import app.adcheck.ad.domain.Content;
import app.adcheck.ad.domain.TemplateType;
import app.adcheck.ad.domain.check.Problem;
import app.adcheck.ad.domain.write.EngineFailure;
import app.adcheck.platform.storage.FileStorage;
import app.adcheck.platform.storage.SignedUrls;
import app.adcheck.shared.domain.UserId;

@RestController
@RequestMapping("/api/contents")
public class ContentController {

	private final AdQueries queries;
	private final EditCopy editCopy;
	private final RewriteCard rewriteCard;
	private final SwapPhoto swapPhoto;
	private final RestoreVersion restoreVersion;
	private final PhotoChoices choices;
	private final ConfirmKnowledge confirmKnowledge;
	private final FileStorage storage;
	private final SignedUrls signedUrls;

	public ContentController(AdQueries queries, EditCopy editCopy, RewriteCard rewriteCard, SwapPhoto swapPhoto,
			RestoreVersion restoreVersion, PhotoChoices choices, ConfirmKnowledge confirmKnowledge, FileStorage storage,
			SignedUrls signedUrls) {
		this.queries = queries;
		this.editCopy = editCopy;
		this.rewriteCard = rewriteCard;
		this.swapPhoto = swapPhoto;
		this.restoreVersion = restoreVersion;
		this.choices = choices;
		this.confirmKnowledge = confirmKnowledge;
		this.storage = storage;
		this.signedUrls = signedUrls;
	}

	/**
	 * 문장 직접 고치기. 새 버전으로 저장하고 카드를 다시 그린다.
	 * 규칙 위반이면 422 + problems, AI 검수 지적이 있고 acceptWarnings가 아니면 422 + warnings.
	 */
	@PostMapping("/{id}/edit")
	Saved edit(UserId user, @PathVariable UUID id, @RequestBody EditCopy.Edit body) {
		return switch (editCopy.edit(user, id, body)) {
			case Saved saved -> saved;
			case EditResult.NeedsConfirmation r -> throw new EditRejected(r.message(), r.problems(), r.warnings());
			case EditResult.Rejected r -> throw new EditRejected(r.message(), r.problems(), r.warnings());
		};
	}

	public record RewriteRequest(@Min(1) int card, @Size(max = 200) String instruction) {
	}

	/** AI로 카드 하나만 다시 쓰기 ("더 짧게", "더 친근하게" 같은 요청). 나머지 카드는 그대로. */
	@PostMapping("/{id}/rewrite")
	Saved rewrite(UserId user, @PathVariable UUID id, @Valid @RequestBody RewriteRequest body) {
		return rewriteCard.rewrite(user, id, body.card(), body.instruction());
	}

	/**
	 * 카드에 넣을 수 있는 사진 하나.
	 *
	 * @param url            사진 주소 (서명, 1시간)
	 * @param name           올릴 때의 파일 이름
	 * @param cards          이 버전에서 이 사진을 쓰는 카드 번호 (비면 안 쓰는 사진)
	 * @param excludedReason AI가 광고에서 뺀 이유 (안 뺐으면 null)
	 * @param allowedCards   이 사진으로 바꿀 수 있는 사진 카드 번호
	 */
	public record PhotoChoiceView(UUID id, String url, String name, List<Integer> cards, String excludedReason,
			List<Integer> allowedCards) {
	}

	/** 카드 사진 바꾸기에서 고를 사진: 이 제품의 사진 전부 (AI가 뺀 사진 포함). 대표 사진 먼저, 그다음 올린 순서 */
	@GetMapping("/{id}/photo-choices")
	List<PhotoChoiceView> photoChoices(UserId user, @PathVariable UUID id) {
		return choices.photoChoices(user, id).stream().map(c -> new PhotoChoiceView(c.asset().id(),
				signedUrls.url(c.asset().storagePath(), Duration.ofHours(1)), c.asset().originalName(), c.cards(),
				c.excludedReason(), c.allowedCards())).toList();
	}

	public record PhotoChange(@Min(1) int card, @NotNull UUID photoId) {
	}

	/**
	 * 카드 하나의 사진 바꾸기. 문장·디자인은 그대로 두고 새 버전으로 다시 그린다. 사진이 들어간 카드만 바꿀 수 있다.
	 * 없는 카드·사진 없는 카드·이 제품 사진이 아님·이미 그 사진이면 400.
	 */
	@PostMapping("/{id}/photo")
	Saved changePhoto(UserId user, @PathVariable UUID id, @Valid @RequestBody PhotoChange body) {
		return swapPhoto.changePhoto(user, id, body.card(), body.photoId());
	}

	/** 이 버전으로 되돌리기: 그대로 복사해 새 최신 버전을 만든다. */
	@PostMapping("/{id}/restore")
	Saved restore(UserId user, @PathVariable UUID id) {
		return restoreVersion.restore(user, id);
	}

	@ExceptionHandler(EditRejected.class)
	ProblemDetail rejected(EditRejected e) {
		var p = ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, e.getMessage());
		p.setProperty("problems", e.problems().stream().map(ProblemJson::of).toList());
		p.setProperty("warnings", e.warnings().stream().map(ProblemJson::of).toList());
		return p;
	}

	@ExceptionHandler(EngineFailure.class)
	ProblemDetail rewriteFailed(EngineFailure e) {
		var p = ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT,
				e.getMessage() + ". 요청을 바꿔 다시 시도하거나 직접 고쳐주세요");
		p.setProperty("problems", e.problems().stream().map(ProblemJson::of).toList());
		p.setProperty("warnings", List.of());
		return p;
	}

	@ExceptionHandler(AiFailure.class)
	ProblemDetail aiUnavailable(AiFailure e) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE,
				"AI가 지금 응답하지 않습니다. 잠시 뒤 다시 시도해주세요 (" + e.getMessage() + ")");
	}

	@ExceptionHandler(RenderException.class)
	ProblemDetail renderFailed(RenderException e) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, "카드를 다시 그리지 못했습니다: " + e.getMessage());
	}

	/** 일반 지식 문장을 사용자가 확인했다. 확인 전에는 게시할 수 없다. */
	@PostMapping("/{id}/confirm-knowledge")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void confirmKnowledge(UserId user, @PathVariable UUID id) {
		confirmKnowledge.confirm(user, id);
	}

	/** 카드 JPEG 전부 + 캡션을 zip으로. */
	@GetMapping("/{id}/download")
	ResponseEntity<byte[]> download(UserId user, @PathVariable UUID id) throws IOException {
		Content c = queries.findContent(user, id);
		var out = new ByteArrayOutputStream();
		try (var zip = new ZipOutputStream(out)) {
			for (int i = 0; i < c.cardPaths().size(); i++) {
				zip.putNextEntry(new ZipEntry("card-%02d.jpg".formatted(i + 1)));
				zip.write(storage.get(c.cardPaths().get(i)));
				zip.closeEntry();
			}
			zip.putNextEntry(new ZipEntry("caption.txt"));
			String caption = c.copy().caption() + "\n\n" + String.join(" ", c.copy().hashtags().stream().limit(TemplateType.HASHTAG_MAX).toList());
			zip.write(caption.getBytes(StandardCharsets.UTF_8));
			zip.closeEntry();
		}
		return ResponseEntity.ok()
				.header(HttpHeaders.CONTENT_DISPOSITION,
						ContentDisposition.attachment().filename("adcheck-v" + c.version() + ".zip").build().toString())
				.contentType(MediaType.parseMediaType("application/zip"))
				.body(out.toByteArray());
	}
	/** HTTP 오류 변환에만 쓰는 예외. 업무 결과는 EditResult다. */
	static class EditRejected extends RuntimeException {
		private final List<Problem> problems;
		private final List<Problem> warnings;
		EditRejected(String message, List<Problem> problems,
				List<Problem> warnings) {
			super(message); this.problems = problems; this.warnings = warnings;
		}
		List<Problem> problems() {
			return problems;
		}
		List<Problem> warnings() {
			return warnings;
		}
	}
}
