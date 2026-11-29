package app.adcheck.platform.storage;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

/** Supabase Storage 비공개 버킷. 서비스 키는 서버에만 있다. */
public class SupabaseFileStorage implements FileStorage {

	private final RestClient http;
	private final String bucket;

	public SupabaseFileStorage(RestClient.Builder builder, String supabaseUrl, String serviceRoleKey, String bucket) {
		this.http = builder.baseUrl(supabaseUrl + "/storage/v1")
				.defaultHeader("Authorization", "Bearer " + serviceRoleKey)
				.defaultHeader("apikey", serviceRoleKey)
				.build();
		this.bucket = bucket;
	}

	@Override
	public void put(String path, byte[] bytes, String contentType) {
		http.post().uri("/object/" + bucket + "/" + path)
				.header("x-upsert", "true")
				.contentType(MediaType.parseMediaType(contentType))
				.body(bytes)
				.retrieve().toBodilessEntity();
	}

	@Override
	public byte[] get(String path) {
		return http.get().uri("/object/" + bucket + "/" + path).retrieve().body(byte[].class);
	}

	@Override
	public void delete(String path) {
		http.delete().uri("/object/" + bucket + "/" + path).retrieve().toBodilessEntity();
	}

	/** 한 번에 읽고 지우는 개수 */
	static final int PAGE = 1000;

	/** 폴더 안을 끝까지 읽어(하위 폴더 포함) 파일 목록을 모은 뒤 한 번에 지운다 */
	@Override
	public void deleteAll(String prefix) {
		String folder = prefix.replaceAll("^/+|/+$", "");
		if (folder.isEmpty()) throw new IllegalArgumentException("저장소 전체는 지울 수 없습니다");
		List<String> files = new ArrayList<>();
		collect(folder, files);
		for (int i = 0; i < files.size(); i += PAGE) {
			http.method(HttpMethod.DELETE).uri("/object/" + bucket).contentType(MediaType.APPLICATION_JSON)
					.body(Map.of("prefixes", files.subList(i, Math.min(i + PAGE, files.size()))))
					.retrieve().toBodilessEntity();
		}
	}

	/** 목록에서 id가 없는 항목은 폴더다 */
	private void collect(String folder, List<String> out) {
		for (int offset = 0;; offset += PAGE) {
			List<Map<String, Object>> page = http.post().uri("/object/list/" + bucket).contentType(MediaType.APPLICATION_JSON)
					.body(Map.of("prefix", folder, "limit", PAGE, "offset", offset))
					.retrieve().body(new ParameterizedTypeReference<List<Map<String, Object>>>() {
					});
			if (page == null || page.isEmpty()) return;
			for (Map<String, Object> e : page) {
				String path = folder + "/" + e.get("name");
				if (e.get("id") == null) collect(path, out);
				else out.add(path);
			}
			if (page.size() < PAGE) return;
		}
	}
}
