package app.adcheck.catalog.adapter.in.web;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import app.adcheck.catalog.application.FactClashException;
import app.adcheck.catalog.application.ReviseFacts;
import app.adcheck.catalog.domain.BrandFact;
import app.adcheck.catalog.domain.FactClashes.Clash;
import app.adcheck.shared.domain.UserId;

/**
 * 사실 확정과 값 바꾸기 (docs/store-flow.md 2장·6장). 남의 사실·제품은 404다.
 * 확정 대기를 버리거나 "지금 값 유지"를 고를 때는 사실 삭제(ProductController)를 쓴다.
 */
@RestController
public class FactController {

	private final ReviseFacts facts;

	public FactController(ReviseFacts facts) {
		this.facts = facts;
	}

	/** @param replaces 이전 값으로 돌릴 옛 사실의 ID */
	public record AdoptInput(@NotNull UUID replaces) {
	}

	public record Adopted(BrandFact adopted, BrandFact retired) {
	}

	/** 일반 확정은 값이 다르면 409와 clashes. 서로 다른 대상이면 keepBoth로 둘 다 확정한다. */
	@PostMapping("/api/facts/{factId}/confirm")
	BrandFact confirm(UserId user, @PathVariable UUID factId, @RequestParam(defaultValue = "false") boolean keepBoth) {
		return facts.confirm(user, factId, keepBoth);
	}

	/** 확정 대기 사실 중 확정된 사실과 값이 다른 짝 */
	@GetMapping("/api/products/{id}/fact-clashes")
	List<Clash> clashes(UserId user, @PathVariable UUID id) {
		return facts.clashes(user, id);
	}

	/** 새 값으로 바꾸기: 새 사실은 확정, 옛 사실은 이전 값 */
	@PostMapping("/api/facts/{factId}/adopt")
	Adopted adopt(UserId user, @PathVariable UUID factId, @Valid @RequestBody AdoptInput input) {
		var result = facts.adopt(user, factId, input.replaces());
		return new Adopted(result.adopted(), result.retired());
	}

	/** 되돌리기: 이전 값 → 확정. 대신했던 사실은 확정 대기로 돌아간다 */
	@PostMapping("/api/facts/{factId}/restore")
	BrandFact restore(UserId user, @PathVariable UUID factId) {
		return facts.restore(user, factId);
	}

	/** 오류 응답(ProblemDetail)에 값이 다른 짝을 clashes로 싣는다 */
	@ExceptionHandler(FactClashException.class)
	@ResponseStatus(HttpStatus.CONFLICT)
	ProblemDetail clash(FactClashException e) {
		var problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
		problem.setProperty("clashes", e.clashes());
		return problem;
	}
}
