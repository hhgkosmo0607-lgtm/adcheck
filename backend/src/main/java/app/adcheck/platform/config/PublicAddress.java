package app.adcheck.platform.config;

import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * 운영 주소 검사: https이고, 인터넷에서 열리는 곳이어야 한다.
 * localhost(끝 점 포함)·*.localhost, 사설·루프백·링크 로컬·CGNAT IPv4, IPv6 루프백·사설(fc00::/7)·링크 로컬, 숫자 하나로 적은 주소를 막는다.
 * 이름은 DNS로 풀지 않는다 (시작 검사가 바깥에 묻지 않게). 같은 규칙: web/build-env.ts
 */
final class PublicAddress {

	private static final Pattern IPV4 = Pattern.compile("\\d{1,3}(\\.\\d{1,3}){3}");
	private static final Pattern DIGITS_AND_DOTS = Pattern.compile("[0-9.]+");

	private PublicAddress() {
	}

	static boolean isPublicHttps(String url) {
		try {
			URI uri = new URI(url);
			String host = uri.getHost();
			if (!"https".equalsIgnoreCase(uri.getScheme()) || host == null || host.isEmpty()) return false;
			return isPublicHost(host.toLowerCase(Locale.ROOT));
		} catch (Exception e) {
			return false;
		}
	}

	/** 호스트가 있는 절대 http(s) 주소인지 (AI 제공자 주소. 내부망·http도 받는다) */
	static boolean isAbsoluteHttp(String url) {
		URI uri = parse(url);
		return uri != null && uri.getScheme() != null && (uri.getScheme().equalsIgnoreCase("http") || uri.getScheme().equalsIgnoreCase("https"))
				&& uri.getHost() != null && !uri.getHost().isEmpty();
	}

	/** 브라우저가 보내는 Origin 모양인지: scheme://host[:port]뿐 (경로·끝의 /·쿼리·프래그먼트·사용자 정보 없음) */
	static boolean isBareOrigin(String url, boolean trailingSlashOk) {
		URI uri = parse(url);
		if (uri == null || uri.getRawUserInfo() != null || uri.getRawQuery() != null || uri.getRawFragment() != null) return false;
		String path = uri.getRawPath() == null ? "" : uri.getRawPath();
		return path.isEmpty() || (trailingSlashOk && path.equals("/"));
	}

	/** 뒤에 경로를 붙여 쓰는 기본 주소인지: 쿼리·프래그먼트·사용자 정보가 없고 /로 끝나지 않는다 (경로는 된다) */
	static boolean isCleanBase(String url) {
		URI uri = parse(url);
		return uri != null && uri.getRawUserInfo() == null && uri.getRawQuery() == null && uri.getRawFragment() == null
				&& !url.endsWith("/") && !url.endsWith("?") && !url.endsWith("#");
	}

	private static URI parse(String url) {
		try {
			return new URI(url);
		} catch (Exception e) {
			return null;
		}
	}

	private static boolean isPublicHost(String host) {
		String name = host;
		while (name.endsWith(".")) name = name.substring(0, name.length() - 1);
		if (name.isEmpty() || name.equals("localhost") || name.endsWith(".localhost")) return false;
		if (name.startsWith("[")) return isPublicIp(name.substring(1, name.length() - 1));
		if (DIGITS_AND_DOTS.matcher(name).matches()) {
			// 2130706433·127.1처럼 숫자로 줄여 적은 주소는 브라우저가 IP로 읽는다. 네 칸으로 바로 적은 것만 받는다
			return IPV4.matcher(name).matches() && isPublicIp(name);
		}
		return true;
	}

	private static boolean isPublicIp(String literal) {
		byte[] b;
		try {
			// 숫자 주소라 DNS에 묻지 않는다
			b = InetAddress.getByName(literal).getAddress();
		} catch (UnknownHostException | SecurityException e) {
			return false;
		}
		if (b.length == 16) {
			boolean mapped = true;
			for (int i = 0; i < 10; i++) mapped &= b[i] == 0;
			mapped &= (b[10] & 0xff) == 0xff && (b[11] & 0xff) == 0xff;
			if (mapped) return isPublicV4(b[12] & 0xff, b[13] & 0xff, b[14] & 0xff, b[15] & 0xff);
			boolean zero = true;
			for (int i = 0; i < 15; i++) zero &= b[i] == 0;
			if (zero) return false; // :: 와 ::1
			int first = b[0] & 0xff;
			if ((first & 0xfe) == 0xfc) return false; // fc00::/7 사설
			return !(first == 0xfe && (b[1] & 0xc0) == 0x80); // fe80::/10 링크 로컬
		}
		return isPublicV4(b[0] & 0xff, b[1] & 0xff, b[2] & 0xff, b[3] & 0xff);
	}

	private static boolean isPublicV4(int a, int b, int c, int d) {
		return !(a == 0 || a == 10 || a == 127 || (a == 169 && b == 254) || (a == 172 && b >= 16 && b <= 31)
				|| (a == 192 && b == 168) || (a == 100 && b >= 64 && b <= 127) || a >= 224);
	}
}
