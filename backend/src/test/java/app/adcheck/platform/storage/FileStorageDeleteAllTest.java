package app.adcheck.platform.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** 계정 삭제용 '폴더째 지우기': 그 사용자 폴더만 지우고, 저장소 전체는 지우지 않는다. */
class FileStorageDeleteAllTest {

	@TempDir
	Path root;

	@Test
	void localDeletesOnlyThatFolder() {
		var storage = new LocalFileStorage(root);
		byte[] jpeg = { (byte) 0xFF, (byte) 0xD8 };
		storage.put("u1/assets/a.jpg", jpeg, "image/jpeg");
		storage.put("u1/contents/c1/card-01.jpg", jpeg, "image/jpeg");
		storage.put("u2/assets/b.jpg", jpeg, "image/jpeg");

		storage.deleteAll("u1/");
		assertThat(root.resolve("u1")).doesNotExist();
		assertThat(root.resolve("u2/assets/b.jpg")).exists();
		storage.deleteAll("u1/"); // 이미 없어도 된다

		assertThatThrownBy(() -> storage.deleteAll("")).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> storage.deleteAll("../")).isInstanceOf(IllegalArgumentException.class);
		assertThat(root.resolve("u2/assets/b.jpg")).exists();
	}

	@Test
	void supabaseListsSubfoldersThenDeletesAllFilesAtOnce() {
		RestClient.Builder builder = RestClient.builder();
		MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
		var storage = new SupabaseFileStorage(builder, "https://x.supabase.co", "service-key", "adcheck");
		String list = "https://x.supabase.co/storage/v1/object/list/adcheck";

		// 목록에서 id가 없는 항목은 폴더: 그 안을 다시 읽는다
		server.expect(requestTo(list)).andExpect(method(HttpMethod.POST))
				.andExpect(header("Authorization", "Bearer service-key")).andExpect(jsonPath("$.prefix").value("u1"))
				.andRespond(withSuccess("[{\"name\":\"assets\",\"id\":null},{\"name\":\"a.jpg\",\"id\":\"1\"}]",
						MediaType.APPLICATION_JSON));
		server.expect(requestTo(list)).andExpect(jsonPath("$.prefix").value("u1/assets"))
				.andRespond(withSuccess("[{\"name\":\"b.jpg\",\"id\":\"2\"}]", MediaType.APPLICATION_JSON));
		server.expect(requestTo("https://x.supabase.co/storage/v1/object/adcheck")).andExpect(method(HttpMethod.DELETE))
				.andExpect(jsonPath("$.prefixes.length()").value(2))
				.andExpect(jsonPath("$.prefixes[0]").value("u1/assets/b.jpg"))
				.andExpect(jsonPath("$.prefixes[1]").value("u1/a.jpg"))
				.andRespond(withSuccess());

		storage.deleteAll("u1/");
		server.verify();

		assertThatThrownBy(() -> storage.deleteAll("/")).isInstanceOf(IllegalArgumentException.class);
	}
}
