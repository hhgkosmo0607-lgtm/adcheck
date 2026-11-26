package app.briefly.publishing.application;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import app.briefly.catalog.application.api.BrandDirectory;
import app.briefly.publishing.application.port.IgAccountStore;
import app.briefly.publishing.application.port.InstagramException;
import app.briefly.publishing.application.port.InstagramGateway;
import app.briefly.publishing.application.port.OAuthStateStore;
import app.briefly.publishing.application.port.TokenVault;
import app.briefly.publishing.domain.IgAccount;
import app.briefly.publishing.domain.ReturnTo;
import app.briefly.shared.domain.UserId;
import app.briefly.shared.domain.error.BadRequestException;
import app.briefly.shared.domain.error.ConflictException;
import app.briefly.shared.domain.error.NotFoundException;

/** 인스타 연결 과정 (설계서 5장). */
public class InstagramService {

	private static final Logger log = LoggerFactory.getLogger(InstagramService.class);
	static final String PROVIDER = "INSTAGRAM";

	private final InstagramGateway client;
	private final OAuthStateStore states;
	private final IgAccountStore accounts;
	private final BrandDirectory brands;
	private final TokenVault cipher;

	public InstagramService(InstagramGateway client, OAuthStateStore states, IgAccountStore accounts,
			BrandDirectory brands, TokenVault cipher) {
		this.client = client;
		this.states = states;
		this.accounts = accounts;
		this.brands = brands;
		this.cipher = cipher;
	}

	/** 1~2. 일회용 확인값을 만들어 저장하고 인스타 로그인 주소를 돌려준다. returnTo: 끝나고 돌아갈 곳(웹·앱) */
	public String startConnect(UserId user, UUID brandId, ReturnTo returnTo) {
		if (!client.configured()) throw new ConflictException("인스타 앱 설정이 아직 없습니다 (운영자 설정 필요)");
		if (!brands.belongsTo(user, brandId)) throw new NotFoundException("브랜드");
		return client.authorizeUrl(states.create(user, brandId, PROVIDER, returnTo));
	}

	/** 콜백이 돌려보낼 곳 (state를 지우지 않고 본다) */
	public ReturnTo returnTo(String state) {
		return state == null ? ReturnTo.WEB : states.returnTo(state, PROVIDER);
	}

	public record Connected(UserId user, UUID brandId) {
	}

	/** 3~5. 확인값 검사 → 코드 → 단기 토큰 → 장기 토큰 → 계정 정보 → 암호화 저장. */
	public Connected finishConnect(String code, String state) {
		var s = states.consume(state, PROVIDER)
				.orElseThrow(() -> new BadRequestException("연결 요청이 만료되었거나 올바르지 않습니다. 다시 시도해주세요"));
		var shortToken = step("코드 교환", () -> client.exchangeCode(code));
		var longToken = step("장기 토큰", () -> client.exchangeLongLived(shortToken.accessToken()));
		var profile = step("계정 정보", () -> client.me(longToken.accessToken()));
		if (!profile.professional()) {
			throw new BadRequestException("프로페셔널(크리에이터 또는 비즈니스) 계정만 연결할 수 있어요. "
					+ "인스타 앱 설정 > 계정 유형 및 도구에서 전환한 뒤 다시 연결해주세요");
		}
		// 인스타는 허락한 권한 목록을 함께 돌려준다. 목록이 없거나 게시 권한이 빠졌으면 연결하지 않는다.
		if (!shortToken.permissions().containsAll(InstagramGateway.SCOPES)) {
			throw new BadRequestException("게시 권한을 허락해야 연결할 수 있어요. 다시 연결하면서 모든 권한을 허락해주세요");
		}
		var sealed = cipher.encrypt(longToken.accessToken());
		UUID id = accounts.upsert(s.user(), s.brandId(), profile.userId(), profile.username(),
				profile.profilePictureUrl(), profile.accountType(), sealed.ciphertext(), sealed.keyVersion(),
				TokenVault.last4(longToken.accessToken()), InstagramGateway.SCOPES,
				OffsetDateTime.now().plusSeconds(longToken.expiresInSeconds()));
		accounts.event(s.user(), id, "CONNECTED", "@" + profile.username());
		log.info("인스타 연결 user={} brand={} account=@{} token=…{}", s.user(), s.brandId(), profile.username(),
				TokenVault.last4(longToken.accessToken()));
		return new Connected(s.user(), s.brandId());
	}

	/** 연결이 어느 단계에서 실패했는지 남긴다 (Meta 앱 설정 문제를 찾기 쉽게) */
	private static <T> T step(String name, java.util.function.Supplier<T> call) {
		try {
			return call.get();
		} catch (InstagramException e) {
			log.warn("인스타 연결 단계 실패: {} ({})", name, e.getMessage());
			throw e;
		}
	}

	public void disconnect(UserId user, UUID brandId) {
		var acc = accounts.forBrand(user, brandId).orElseThrow(() -> new NotFoundException("인스타 연결"));
		accounts.disconnect(user, brandId);
		accounts.event(user, acc.id(), "DISCONNECTED", null);
	}

	/** 작업 처리에서만 부른다. 복호화한 토큰은 메모리에서만 쓴다. */
	String token(IgAccount acc) {
		if (acc.tokenEncrypted() == null) throw new ConflictException("인스타 연결이 해제되었습니다");
		return cipher.decrypt(acc.tokenEncrypted(), acc.keyVersion());
	}

	public Optional<IgAccount> account(UserId user, UUID brandId) {
		return accounts.forBrand(user, brandId);
	}

	public void nature(UserId user, UUID brandId, IgAccount.Nature nature) {
		var acc = accounts.forBrand(user, brandId).orElseThrow(() -> new NotFoundException("인스타 연결"));
		accounts.setNature(user, acc.id(), nature);
	}

	public void autoPublish(UserId user, UUID brandId, boolean enabled) {
		var acc = accounts.forBrand(user, brandId).orElseThrow(() -> new NotFoundException("인스타 연결"));
		accounts.setAutoPublish(user, acc.id(), enabled);
		accounts.event(user, acc.id(), enabled ? "AUTO_PUBLISH_ON" : "AUTO_PUBLISH_OFF", null);
	}
}
