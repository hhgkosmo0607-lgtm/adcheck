package app.adcheck.publishing.application.port;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface InstagramGateway {
	public static final List<String> SCOPES = List.of("instagram_business_basic", "instagram_business_content_publish");
	public record ShortToken(String accessToken, String userId, List<String> permissions) {
	}

	public record LongToken(String accessToken, long expiresInSeconds) {
	}

	public record Profile(String userId, String username, String profilePictureUrl, String accountType) {

		public boolean professional() {
			return "BUSINESS".equalsIgnoreCase(accountType) || "MEDIA_CREATOR".equalsIgnoreCase(accountType)
					|| "CREATOR".equalsIgnoreCase(accountType);
		}
	}

	boolean configured();
	String authorizeUrl(String state);
	ShortToken exchangeCode(String code);
	LongToken exchangeLongLived(String shortToken);
	Profile me(String token);
	String publishCarousel(String igUserId, String token, List<String> imageUrls, String caption, List<String> altTexts);
	String permalink(String mediaId, String token);

	/** 이 계정의 최근 게시물 중 캡션이 같고 {@code since} 뒤에 올라간 것 (게시 결과가 애매할 때 실제로 올라갔는지 확인) */
	Optional<RecentPost> findRecentPost(String igUserId, String token, String caption, Instant since);

	record RecentPost(String mediaId, String permalink) {
	}
}
