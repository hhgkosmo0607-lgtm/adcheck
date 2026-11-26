package app.briefly.account.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import app.briefly.account.adapter.out.persistence.AiConnectionRepository;
import app.briefly.account.domain.Pkce;
import app.briefly.platform.crypto.TokenCipher;
import app.briefly.shared.domain.UserId;
import app.briefly.support.ApiTest;
import app.briefly.support.IntegrationTest;

/** 실제 OpenRouter 없이 코드 교환·저장·사용자 분리를 함께 확인한다. */
@IntegrationTest
class AiConnectionFlowTest extends ApiTest {
    static final String FAKE_KEY = "fake-openrouter-key-abcd";
    static final HttpServer server = server();
    static volatile JsonNode exchanged;
    @Autowired JdbcClient db;
    @Autowired TokenCipher cipher;
    @Autowired AiConnectionRepository connections;

    static HttpServer server() {
        try {
            var http = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            http.createContext("/auth/keys", ex -> {
                exchanged = JsonMapper.builder().build().readTree(ex.getRequestBody().readAllBytes());
                boolean ok = exchanged.path("code").asString().equals("good");
                byte[] body = (ok ? "{\"key\":\"" + FAKE_KEY + "\"}" : "{\"error\":\"" + FAKE_KEY + "\"}").getBytes(StandardCharsets.UTF_8);
                ex.getResponseHeaders().add("Content-Type", "application/json");
                ex.sendResponseHeaders(ok ? 200 : 400, body.length);
                ex.getResponseBody().write(body);
                ex.close();
            });
            http.start();
            return http;
        } catch (Exception e) { throw new IllegalStateException("가짜 HTTP 서버 시작 실패", e); }
    }

    @DynamicPropertySource static void settings(DynamicPropertyRegistry registry) {
        registry.add("briefly.openrouter.base-url", () -> "http://127.0.0.1:" + server.getAddress().getPort());
        registry.add("briefly.openrouter.auth-url", () -> "http://127.0.0.1:" + server.getAddress().getPort() + "/auth");
    }
    @AfterAll static void stop() { server.stop(0); }

    String start(User user, String returnTo) throws Exception {
        String url = json(call(user, post("/api/ai-connections/openrouter/connect").param("returnTo", returnTo))
                .andExpect(status().isOk())).path("url").asString();
        var query = UriComponentsBuilder.fromUriString(url).build().getQueryParams();
        String state = query.getFirst("state");
        String verifier = db.sql("select code_verifier from oauth_states where state = :state")
                .param("state", state).query(String.class).single();
        assertThat(query.getFirst("code_challenge")).isEqualTo(new Pkce(state, verifier).challenge());
        assertThat(query.getFirst("code_challenge_method")).isEqualTo("S256");
        assertThat(query.getFirst("key_label")).isEqualTo("Briefly");
        assertThat(url).contains("/api/public/ai-connections/openrouter/callback").doesNotContain(verifier);
        assertThat(db.sql("select count(*) from oauth_states where state = :s and brand_id is not null").param("s", state)
                .query(Integer.class).single()).isZero();
        return state;
    }

    String callback(String code, String state) throws Exception {
        return mvc.perform(get("/api/public/ai-connections/openrouter/callback").param("code", code).param("state", state))
                .andExpect(status().isFound()).andReturn().getResponse().getHeader("Location");
    }

    @Test void connectsEncryptsAndReturnsOnlyLastFourThenDisconnects() throws Exception {
        var user = newUser();
        String state = start(user, "WEB");
        assertThat(callback("good", state)).contains("/account/ai?result=ok").doesNotContain(FAKE_KEY);
        assertThat(exchanged.path("code_verifier").asString()).matches("[A-Za-z0-9_-]{43}");
        assertThat(exchanged.path("code_challenge_method").asString()).isEqualTo("S256");
        assertThat(stateCount(state)).isZero();
        var listed = json(getAs(user, "/api/ai-connections"));
        assertThat(listed.path(0).path("status").asString()).isEqualTo("CONNECTED");
        assertThat(listed.path(0).path("keyLast4").asString()).isEqualTo("abcd");
        assertThat(listed.toString()).doesNotContain(FAKE_KEY, "keyEncrypted", "keyVersion");
        String encrypted = db.sql("select key_encrypted from ai_connections where user_id = :id").param("id", user.id()).query(String.class).single();
        assertThat(encrypted).isNotEqualTo(FAKE_KEY);
        assertThat(cipher.decrypt(encrypted, 1)).isEqualTo(FAKE_KEY);
        call(user, delete("/api/ai-connections/openrouter")).andExpect(status().isNoContent());
        assertThat(json(getAs(user, "/api/ai-connections")).size()).isZero();
    }

    @Test void separatesUsersAndRejectsForeignAuthenticatedCallback() throws Exception {
        var owner = newUser(); var other = newUser();
        String state = start(owner, "WEB");
        var bad = call(other, get("/api/public/ai-connections/openrouter/callback").param("code", "good").param("state", state))
                .andReturn().getResponse().getHeader("Location");
        assertThat(bad).contains("result=error");
        assertThat(stateCount(state)).isEqualTo(1);
        callback("good", state);
        assertThat(json(getAs(other, "/api/ai-connections")).size()).isZero();
        call(other, delete("/api/ai-connections/openrouter")).andExpect(status().isNoContent());
        assertThat(json(getAs(owner, "/api/ai-connections")).size()).isEqualTo(1);
        assertThat(connections.openRouter(new UserId(other.id()))).isEmpty();
    }

    @Test void rejectsExpiredUnknownReusedAndOtherProviderStates() throws Exception {
        var user = newUser();
        String expired = start(user, "WEB");
        db.sql("update oauth_states set created_at = now() - interval '11 minutes' where state = :s").param("s", expired).update();
        assertThat(callback("good", expired)).contains("result=error");
        assertThat(stateCount(expired)).isZero();
        assertThat(callback("good", "unknown")).contains("result=error");
        String other = start(user, "WEB");
        db.sql("update oauth_states set provider = 'INSTAGRAM' where state = :s").param("s", other).update();
        assertThat(callback("good", other)).contains("result=error");
        assertThat(stateCount(other)).isEqualTo(1);
        String valid = start(user, "WEB");
        assertThat(callback("good", valid)).contains("result=ok");
        assertThat(callback("good", valid)).contains("result=error");
    }

    @Test void cancelsAndFailsSafelyAndReturnsToApp() throws Exception {
        var user = newUser();
        String state = start(user, "APP");
        assertThat(callback(null, state)).startsWith("briefly://ai/account/ai?result=cancelled");
        assertThat(stateCount(state)).isZero();
        assertThat(callback(null, null)).contains("result=cancelled");
        state = start(user, "APP");
        assertThat(callback("bad", state)).startsWith("briefly://ai/account/ai?result=error").doesNotContain(FAKE_KEY);
        assertThat(stateCount(state)).isZero();
        assertThat(callback("good", start(user, "APP"))).startsWith("briefly://ai/account/ai?result=ok");
        call(user, post("/api/ai-connections/openrouter/connect").param("returnTo", "https://evil.invalid"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/ai-connections")).andExpect(status().isUnauthorized());
    }

    @Test void reconnectClearsAttentionAndOldInFlightKeyCannotChangeNewConnection() throws Exception {
        var user = newUser(); var id = new UserId(user.id());
        callback("good", start(user, "WEB"));
        var old = connections.openRouter(id).orElseThrow();
        connections.needsAttention(id, old);
        assertThat(connections.openRouter(id)).isEmpty();
        assertThat(json(getAs(user, "/api/ai-connections")).path(0).path("status").asString()).isEqualTo("NEEDS_ATTENTION");
        callback("good", start(user, "WEB"));
        connections.needsAttention(id, old);
        connections.used(id, old);
        var fresh = connections.openRouter(id).orElseThrow();
        assertThat(fresh.revision()).isNotEqualTo(old.revision());
        assertThat(json(getAs(user, "/api/ai-connections")).path(0).path("lastUsedAt").isNull()).isTrue();
        connections.used(id, fresh);
        assertThat(json(getAs(user, "/api/ai-connections")).path(0).path("lastUsedAt").isNull()).isFalse();
        // DeleteAccount가 쓰는 users 삭제 외래키로 연결과 미완료 PKCE도 사라진다.
        String pending = start(user, "WEB");
        db.sql("delete from users where id = :id").param("id", user.id()).update();
        assertThat(connections.list(id)).isEmpty();
        assertThat(stateCount(pending)).isZero();
    }

    int stateCount(String state) {
        return db.sql("select count(*) from oauth_states where state = :s").param("s", state).query(Integer.class).single();
    }
}
