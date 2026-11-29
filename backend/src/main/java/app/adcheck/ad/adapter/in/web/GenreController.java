package app.adcheck.ad.adapter.in.web;

import java.util.Arrays;
import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import app.adcheck.ad.domain.Genre;
import app.adcheck.ad.domain.TemplateType;
import app.adcheck.ad.domain.brief.BriefResolver;

/** 광고 장르 목록. 화면의 장르 고르기에 쓴다 (준비 중인 장르는 이유와 함께 내려준다). */
@RestController
public class GenreController {

	public record GenreView(Genre id, String label, String hint, boolean available, String notReady, TemplateType template,
			int minCards, int maxCards, int defaultCards, List<String> evidenceOptions) {
	}

	@GetMapping("/api/genres")
	List<GenreView> genres() {
		return Arrays.stream(Genre.values())
				.map(g -> new GenreView(g, g.label(), g.hint(), g.available(), g.notReady(), g.template(),
						g.template().minCards(), TemplateType.MAX_CARDS, TemplateType.DEFAULT_CARDS,
						BriefResolver.evidenceOptions(g).stream().map(o -> o.value()).toList())).toList();
	}
}
