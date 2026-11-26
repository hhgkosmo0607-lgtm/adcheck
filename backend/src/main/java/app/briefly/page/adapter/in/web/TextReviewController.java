package app.briefly.page.adapter.in.web;

import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import app.briefly.page.adapter.in.web.PageViews.TextFinding;
import app.briefly.page.adapter.in.web.PageViews.TextReviewView;
import app.briefly.page.application.ReviewText;
import app.briefly.shared.domain.UserId;

/** 받은 글 검수 API (docs/store-flow.md 5장). 저장하지 않는다. 남의 제품은 404, 2만 자를 넘으면 400이다. */
@RestController
public class TextReviewController {

	private final ReviewText review;

	public TextReviewController(ReviewText review) {
		this.review = review;
	}

	/**
	 * @param text      검수할 글 (붙여 넣은 그대로, 2만 자까지)
	 * @param sponsored 협찬·광고 글인지 (비우면 아님). 맞으면 광고 표시 문구가 있는지도 본다
	 */
	public record TextReviewInput(@NotBlank String text, Boolean sponsored) {
	}

	@PostMapping("/api/products/{id}/text-reviews")
	TextReviewView review(UserId user, @PathVariable UUID id, @Valid @RequestBody TextReviewInput body) {
		var result = review.review(user, id, body.text(), Boolean.TRUE.equals(body.sponsored()));
		return new TextReviewView(result.passed(), result.findings().stream()
				.map(l -> new TextFinding(l.rule(), l.severity(), l.sentence(), l.found(), l.suggest(), l.message())).toList());
	}
}
