package app.briefly.account.adapter.in.web;

import static app.briefly.account.domain.ConsentVersions.PRIVACY_VERSION;
import static app.briefly.account.domain.ConsentVersions.TERMS_VERSION;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import app.briefly.account.domain.Kind;
import app.briefly.account.domain.Latest;
import app.briefly.account.application.port.ConsentStore;
import app.briefly.shared.domain.UserId;
import app.briefly.shared.domain.error.BadRequestException;

/**
 * 가입 동의 (설계서 15장). 약관·개인정보 필수 동의와 마케팅 수신 선택 동의를 따로 받고, 날짜와 버전을 남긴다.
 * 약관이나 개인정보처리방침 버전이 바뀌면 needsConsent가 다시 true가 되어 화면이 동의를 다시 받는다.
 */
@RestController
public class ConsentController {

	private final ConsentStore consents;

	public ConsentController(ConsentStore consents) {
		this.consents = consents;
	}

	public record ConsentStatus(String termsVersion, String privacyVersion, boolean needsConsent, boolean marketing) {
	}

	public record ConsentInput(boolean terms, boolean privacy, boolean age14, boolean marketing) {
	}

	@GetMapping("/api/me/consents")
	ConsentStatus status(UserId user) {
		var latest = consents.latest(user);
		boolean ok = current(latest.get(Kind.TERMS), TERMS_VERSION) && current(latest.get(Kind.PRIVACY), PRIVACY_VERSION)
				&& latest.containsKey(Kind.AGE_14) && latest.get(Kind.AGE_14).agreed();
		var marketing = latest.get(Kind.MARKETING);
		return new ConsentStatus(TERMS_VERSION, PRIVACY_VERSION, !ok, marketing != null && marketing.agreed());
	}

	@PostMapping("/api/me/consents")
	ConsentStatus agree(UserId user, @RequestBody ConsentInput input) {
		if (!input.age14()) throw new BadRequestException("만 14세 미만은 가입할 수 없습니다");
		if (!input.terms() || !input.privacy()) throw new BadRequestException("필수 동의 항목을 확인해주세요");
		consents.record(user, Kind.TERMS, TERMS_VERSION, true);
		consents.record(user, Kind.PRIVACY, PRIVACY_VERSION, true);
		consents.record(user, Kind.AGE_14, TERMS_VERSION, true);
		consents.record(user, Kind.MARKETING, TERMS_VERSION, input.marketing());
		return status(user);
	}

	private static boolean current(Latest l, String version) {
		return l != null && l.agreed() && version.equals(l.version());
	}
}
