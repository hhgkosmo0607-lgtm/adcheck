package app.adcheck.platform.storage;

import java.net.URI;

import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/** 요청 호스트에 맞춰 설정된 화면용 주소를 고른다. 요청의 주소를 그대로 내주지는 않는다. */
record ImageBaseUrl(String publicBaseUrl, String browserBaseUrl) {

	String current() {
		if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes)) {
			return browserBaseUrl;
		}
		var request = attributes.getRequest();
		return select(request.getServerName(), request.getHeader("X-Forwarded-Host"));
	}

	String select(String requestHost, String forwardedHost) {
		// 프록시가 덧붙인 목록에서는 원래 접속 호스트인 첫 항목을 쓴다.
		String host = forwardedHost == null || forwardedHost.isBlank()
				? requestHost : forwardedHost.split(",", 2)[0].trim();
		String publicHost = hostOf(publicBaseUrl);
		return publicHost != null && publicHost.equalsIgnoreCase(hostOf("//" + host))
				? publicBaseUrl : browserBaseUrl;
	}

	private static String hostOf(String address) {
		try {
			return URI.create(address).getHost();
		} catch (IllegalArgumentException e) {
			return null;
		}
	}
}
