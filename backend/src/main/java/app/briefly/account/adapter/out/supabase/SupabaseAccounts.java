package app.briefly.account.adapter.out.supabase;

import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import app.briefly.account.application.port.LoginAccounts;
import app.briefly.platform.config.BrieflyProperties;

/**
 * Supabase 로그인 계정 지우기 (관리자 API, 서버 전용 service_role 키).
 * Supabase 주소나 키가 없으면(로컬 개발·테스트) 아무것도 하지 않는다.
 */
@Component
public class SupabaseAccounts implements LoginAccounts {

	private final RestClient http;

	@Autowired
	public SupabaseAccounts(BrieflyProperties props, RestClient.Builder builder) {
		this(props.auth().supabaseUrl(), props.storage().serviceRoleKey(), builder);
	}

	SupabaseAccounts(String url, String key, RestClient.Builder builder) {
		this.http = blank(url) || blank(key) ? null
				: builder.clone().baseUrl(url + "/auth/v1")
						.defaultHeader("Authorization", "Bearer " + key)
						.defaultHeader("apikey", key)
						.build();
	}

	/** @return 지웠거나 이미 없으면 true, 설정이 없어 건너뛰었으면 false */
	public boolean delete(UUID userId) {
		if (http == null) return false;
		try {
			http.delete().uri("/admin/users/{id}", userId).retrieve().toBodilessEntity();
		} catch (HttpClientErrorException.NotFound e) {
			// 이미 지워졌다 (계정 삭제를 다시 부른 경우)
		}
		return true;
	}

	private static boolean blank(String s) {
		return s == null || s.isBlank();
	}
}
