package app.briefly.catalog.adapter.out.web;

import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.Locale;

/** 공개 웹 주소만 허용한다. */
final class SafeAddress {
	private SafeAddress() {
	}

	static class BlockedAddress extends Exception {
	}

	static void check(URI uri) throws BlockedAddress, UnknownHostException {
		String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
		if (!scheme.equals("http") && !scheme.equals("https")) throw new BlockedAddress();
		if (uri.getHost() == null || uri.getUserInfo() != null) throw new BlockedAddress();
		int port = uri.getPort();
		if (port != -1 && port != 80 && port != 443) throw new BlockedAddress();
		for (InetAddress a : InetAddress.getAllByName(uri.getHost())) {
			if (!isPublic(a)) throw new BlockedAddress();
		}
	}

	static boolean isPublic(InetAddress a) {
		if (a.isAnyLocalAddress() || a.isLoopbackAddress() || a.isLinkLocalAddress() || a.isSiteLocalAddress()
				|| a.isMulticastAddress()) {
			return false;
		}
		byte[] b = a.getAddress();
		if (b.length == 4) {
			int f = b[0] & 0xff, s = b[1] & 0xff;
			if (f == 0 || f == 127 || f >= 224) return false;
			if (f == 100 && s >= 64 && s <= 127) return false; // 통신사 공유 주소
			if (f == 169 && s == 254) return false; // 클라우드 메타데이터
			if (f == 198 && (s == 18 || s == 19)) return false;
			return true;
		}
		return (b[0] & 0xfe) != 0xfc; // IPv6 고유 로컬 fc00::/7
	}
}
