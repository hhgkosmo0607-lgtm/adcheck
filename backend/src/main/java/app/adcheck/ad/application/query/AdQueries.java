package app.adcheck.ad.application.query;

import java.util.List;
import java.util.UUID;

import app.adcheck.ad.application.port.AdRequestStore;
import app.adcheck.ad.application.port.CatalogReader;
import app.adcheck.ad.application.port.ContentStore;
import app.adcheck.ad.application.port.PostStatusReader;
import app.adcheck.ad.domain.AdRequest;
import app.adcheck.ad.domain.AdSubject;
import app.adcheck.ad.domain.Content;
import app.adcheck.ad.domain.CardSpec;
import app.adcheck.ad.domain.context.AdProduct;
import app.adcheck.ad.domain.write.ReviewRound;
import app.adcheck.shared.application.port.JobReader;
import app.adcheck.shared.domain.JobKind;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.error.NotFoundException;

/** 목록·상세·버전·검수와 게시 여부를 모아 읽는다. 화면 주소 조립은 웹이 맡는다. */
public class AdQueries {
	private final AdRequestStore requests;
	private final ContentStore contents;
	private final JobReader jobs;
	private final CatalogReader catalog;
	private final PostStatusReader posts;

	public AdQueries(AdRequestStore requests, ContentStore contents, JobReader jobs, CatalogReader catalog,
			PostStatusReader posts) {
		this.requests = requests;
		this.contents = contents;
		this.jobs = jobs;
		this.catalog = catalog;
		this.posts = posts;
	}

	public record Summary(AdRequest request, JobReader.Snapshot job, Content latest, boolean published, String subjectName) {}
	public record Details(AdRequest request, JobReader.Snapshot job, Content latest, String subjectName, String evidence) {}
	public record Version(Content content, boolean published) {}
	public record ContentDetails(Content content, boolean latest, List<ReviewRound> reviews) {}
	public List<Summary> list(UserId user) {
		return requests.list(user, 50).stream().map(r -> {
			var job = jobs.latestFor(user, r.id(), JobKind.GENERATE).orElse(null);
			var latest = contents.latest(user, r.id()).orElse(null);
			return new Summary(r, job, latest, latest != null && posts.anyPublished(user, r.id()), subjectName(user, r));
		}).toList();
	}

	public Details get(UserId user, UUID id) {
		var r = requests.find(user, id).orElseThrow(() -> new NotFoundException("요청"));
		var job = jobs.latestFor(user, id, JobKind.GENERATE).orElse(null);
		var latest = contents.latest(user, id).orElse(null);
		var product = r.productId() == null ? null : catalog.findProduct(user, r.productId()).orElse(null);
		String evidence = product == null || r.brief().keyFactId() == null ? null
			: catalog.facts(user, product.id()).stream().filter(f -> f.code().equals(r.brief().keyFactId())).findFirst().map(f -> f.evidence()).orElse(null);
		return new Details(r, job, latest, subjectName(user, r, product == null ? null : product.name()), evidence);
	}

	public List<Version> versions(UserId user, UUID id) {
		requests.find(user, id).orElseThrow(() -> new NotFoundException("요청"));
		return contents.versions(user, id).stream().map(c -> new Version(c, posts.isPublished(user, c.id()))).toList();
	}

	public Content version(UserId user, UUID id, int version) {
		return contents.byVersion(user, id, version).orElseThrow(() -> new NotFoundException("버전"));
	}

	/** 편집 칸 제한도 저장된 브리프의 방향·버전으로 복원한다. */
	public List<CardSpec> specsFor(UserId user, Content content) {
		var request = requests.find(user, content.requestId()).orElseThrow(() -> new NotFoundException("요청"));
		return content.copy().specs(request.brief().look().creativeChoice());
	}

	public Content findContent(UserId user, UUID id) {
		return contents.find(user, id).orElseThrow(() -> new NotFoundException("결과물"));
	}

	public ContentDetails content(UserId user, Content c) {
		boolean latest = contents.latest(user, c.requestId()).map(l -> l.id().equals(c.id())).orElse(false);
		return new ContentDetails(c, latest, contents.reviews(user, c.id()));
	}

	private String subjectName(UserId user, AdRequest r) {
		String product = r.productId() == null ? null : catalog.findProduct(user, r.productId()).map(AdProduct::name).orElse(null);
		return subjectName(user, r, product);
	}

	private String subjectName(UserId user, AdRequest r, String fallback) {
		var subject = r.brief().subject();
		if (subject == null) return fallback;
		if (subject.mode() == AdSubject.Mode.TOPIC) return subject.topic();
		return String.join(" · ", subject.productIds().stream().map(id -> catalog.findProduct(user, id).map(AdProduct::name).orElse("제품")).toList());
	}
}
