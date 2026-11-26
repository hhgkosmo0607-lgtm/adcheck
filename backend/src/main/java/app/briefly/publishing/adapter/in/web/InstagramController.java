package app.briefly.publishing.adapter.in.web;

import java.net.URI;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.NotNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;

import app.briefly.platform.config.BrieflyProperties;
import app.briefly.publishing.application.InstagramService;
import app.briefly.publishing.application.PublishService;
import app.briefly.publishing.application.port.InstagramException;
import app.briefly.publishing.domain.IgAccount;
import app.briefly.publishing.domain.Post;
import app.briefly.publishing.domain.ReturnTo;
import app.briefly.shared.domain.UserId;
import app.briefly.shared.domain.error.BadRequestException;

@RestController
public class InstagramController {

	private static final Logger log = LoggerFactory.getLogger(InstagramController.class);

	private final InstagramService service;
	private final PublishService publishService;
	private final BrieflyProperties props;

	public InstagramController(InstagramService service, PublishService publishService,
			BrieflyProperties props) {
		this.service = service;
		this.publishService = publishService;
		this.props = props;
	}

	/** 화면 표시용. 토큰은 절대 내보내지 않는다. */
	public record IgAccountView(UUID id, String username, String profilePictureUrl, IgAccount.Nature nature,
			IgAccount.Status status, OffsetDateTime expiresAt, boolean canPublish, boolean autoPublish) {

		static IgAccountView of(IgAccount a) {
			OffsetDateTime now = OffsetDateTime.now();
			IgAccount.Status shown = a.status() != IgAccount.Status.DISCONNECTED && !a.canPublish(now)
					? IgAccount.Status.EXPIRED : a.status();
			return new IgAccountView(a.id(), a.username(), a.profilePictureUrl(), a.nature(), shown, a.expiresAt(),
					a.canPublish(now), a.autoPublish());
		}
	}

	public record ConnectUrl(String url) {
	}

	public record NatureInput(@NotNull IgAccount.Nature nature) {
	}

	public record AutoPublishInput(boolean enabled) {
	}

	public record PublishInput(@NotNull UUID igAccountId) {
	}

	/** status가 QUEUED인데 scheduledAt이 있으면 하루 한도 등으로 미뤄져 그 시각에 다시 시도한다 (error에 이유). */
	public record PostView(UUID id, String status, String permalink, String error, OffsetDateTime createdAt,
			OffsetDateTime publishedAt, OffsetDateTime scheduledAt) {
	}

	@GetMapping("/api/brands/{brandId}/instagram")
	ResponseEntity<IgAccountView> get(UserId user, @PathVariable UUID brandId) {
		return service.account(user, brandId).filter(a -> a.status() != IgAccount.Status.DISCONNECTED)
				.map(a -> ResponseEntity.ok(IgAccountView.of(a)))
				.orElse(ResponseEntity.noContent().build());
	}

	/**
	 * 인스타 연결 시작. returnTo=APP이면 연결이 끝난 뒤 앱 주소(briefly.instagram.app-return-url)로 돌아간다.
	 * 앱 주소는 요청에서 받지 않으므로 아무 주소로나 돌려보낼 수 없다. 빼면 화면(WEB).
	 */
	@PostMapping("/api/brands/{brandId}/instagram/connect")
	ConnectUrl connect(UserId user, @PathVariable UUID brandId,
			@RequestParam(defaultValue = "WEB") ReturnTo returnTo) {
		return new ConnectUrl(service.startConnect(user, brandId, returnTo));
	}

	/**
	 * 인스타가 돌려보내는 주소. 로그인 헤더가 없으므로 state로 사용자를 찾는다. 끝나면 연결을 시작한 곳(화면 또는 앱)으로
	 * 돌려보낸다. 결과 값(result=ok|error|cancelled, brandId, message)은 둘이 같다.
	 */
	@GetMapping("/api/public/instagram/callback")
	ResponseEntity<Void> callback(@RequestParam(required = false) String code,
			@RequestParam(required = false) String state, @RequestParam(name = "error", required = false) String error) {
		var redirect = UriComponentsBuilder.fromUriString(service.returnTo(state) == ReturnTo.APP
				? props.instagram().appReturnUrl()
				: props.webOrigin() + "/instagram/connected");
		if (error != null || code == null || state == null) {
			redirect.queryParam("result", "cancelled");
		} else {
			try {
				var done = service.finishConnect(code, state);
				redirect.queryParam("result", "ok").queryParam("brandId", done.brandId());
			} catch (BadRequestException e) {
				redirect.queryParam("result", "error").queryParam("message", e.getMessage());
			} catch (InstagramException e) {
				log.warn("인스타 연결 실패: {} ({})", e.getMessage(), e.kind());
				// 운영자 쪽 문제는 그대로 알린다 (다시 시도하라고 하면 사용자가 계속 같은 실패를 겪는다)
				String message = e.kind() == InstagramException.Kind.APP_BLOCKED ? e.getMessage()
						: "인스타 연결에 실패했습니다. 다시 시도해주세요";
				redirect.queryParam("result", "error").queryParam("message", message);
			} catch (RuntimeException e) {
				// 서버 설정 문제 등: 백엔드 오류 화면 대신 화면으로 돌려보낸다
				log.error("인스타 연결 중 오류", e);
				redirect.queryParam("result", "error").queryParam("message", "연결 중 오류가 났습니다. 잠시 뒤 다시 시도해주세요");
			}
		}
		return ResponseEntity.status(HttpStatus.FOUND).location(URI.create(redirect.encode().build().toUriString())).build();
	}

	@PutMapping("/api/brands/{brandId}/instagram/nature")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void nature(UserId user, @PathVariable UUID brandId, @RequestBody NatureInput input) {
		service.nature(user, brandId, input.nature());
	}

	/** 자동 게시 켜기·끄기. 켜면 검수를 통과하고 확인할 문장이 없는 광고를 만들자마자 올린다. */
	@PutMapping("/api/brands/{brandId}/instagram/auto-publish")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void autoPublish(UserId user, @PathVariable UUID brandId, @RequestBody AutoPublishInput input) {
		service.autoPublish(user, brandId, input.enabled());
	}

	@DeleteMapping("/api/brands/{brandId}/instagram")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void disconnect(UserId user, @PathVariable UUID brandId) {
		service.disconnect(user, brandId);
	}

	@PostMapping("/api/contents/{contentId}/publish")
	@ResponseStatus(HttpStatus.ACCEPTED)
	PostView publish(UserId user, @PathVariable UUID contentId, @RequestBody PublishInput input) {
		UUID postId = publishService.publish(user, contentId, input.igAccountId());
		return view(publishService.post(user, postId));
	}

	@GetMapping("/api/contents/{contentId}/posts")
	List<PostView> posts(UserId user, @PathVariable UUID contentId) {
		return publishService.posts(user, contentId).stream().map(InstagramController::view).toList();
	}

	private static PostView view(Post p) {
		return new PostView(p.id(), p.status().name(), p.permalink(), p.error(), p.createdAt(), p.publishedAt(), p.scheduledAt());
	}
}
