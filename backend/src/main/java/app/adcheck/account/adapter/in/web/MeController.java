package app.adcheck.account.adapter.in.web;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.error.BadRequestException;

@RestController
public class MeController {

	private final app.adcheck.account.application.DeleteAccount deletion;

	public MeController(app.adcheck.account.application.DeleteAccount deletion) {
		this.deletion = deletion;
	}

	public record Me(UUID id) {
	}

	@GetMapping("/api/me")
	Me me(UserId user) {
		return new Me(user.value());
	}

	/** @param confirm 실수로 지우지 않게 true를 꼭 보낸다 */
	public record DeleteAccount(Boolean confirm) {
	}

	/**
	 * 계정 삭제 (되돌릴 수 없음): 브랜드·제품·사진·광고·게시 기록·인스타 연결과 로그인 계정까지 지운다.
	 * 인스타에 이미 올라간 게시물은 남는다. 끝나면 화면·앱은 로그아웃한다. 다시 불러도 204 (남은 것을 마저 지운다).
	 */
	@PostMapping("/api/me/delete")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void deleteAccount(UserId user, @RequestBody(required = false) DeleteAccount body) {
		if (body == null || !Boolean.TRUE.equals(body.confirm())) {
			throw new BadRequestException("계정을 지우려면 확인이 필요합니다 (confirm: true)");
		}
		deletion.delete(user);
	}
}
