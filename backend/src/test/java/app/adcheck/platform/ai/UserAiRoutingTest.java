package app.adcheck.platform.ai;

import static org.assertj.core.api.Assertions.*;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;
import app.adcheck.platform.config.AdcheckProperties;
import app.adcheck.platform.config.GeminiProperties;
import app.adcheck.platform.config.LlmProperties;
import app.adcheck.platform.config.OpenRouterProperties;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.ai.AiCaller;
import app.adcheck.shared.domain.ai.Stage;

class UserAiRoutingTest {
    final UserId owner = new UserId(UUID.randomUUID()), other = new UserId(UUID.randomUUID());
    final MemoryKeys keys = new MemoryKeys();
    final List<String> seen = new ArrayList<>();
    HttpServer server;
    ChatLlmClient client;
    int userStatus = 200;
    boolean fallbackWorks;
    final ListAppender<ILoggingEvent> logs = new ListAppender<>();

    @BeforeEach void start() throws Exception {
        keys.keys.put(owner, new UserAiKeys.Key("fake-user-key", "revision"));
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", ex -> {
            var body = JsonMapper.builder().build().readTree(ex.getRequestBody().readAllBytes());
            var model = body.path("model").asString();
            var path = ex.getRequestURI().getPath();
            seen.add(path + " " + ex.getRequestHeaders().getFirst("Authorization") + " " + model);
            boolean user = path.startsWith("/user/");
            int status = user && !(fallbackWorks && model.equals("openai/fallback")) ? userStatus : 200;
            String json = status == 200 ? "{\"model\":\"" + model + "\",\"choices\":[{\"message\":{\"content\":\"{}\"}}],\"usage\":{\"cost\":0.0123}}"
                    : "{\"error\":\"fake-user-key\"}";
            byte[] response = json.getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(status, response.length);
            ex.getResponseBody().write(response);
            ex.close();
        });
        server.start();
        String base = "http://127.0.0.1:" + server.getAddress().getPort();
        var props = new AdcheckProperties(null, null, null, null,
                new AdcheckProperties.Fal(base, "", "BASIC", Duration.ofSeconds(3)), null, null, null, null);
        var models = new ModelConfig(null) {
            @Override public Models get(Stage stage, String tier) { return new Models("google/" + stage.name(), "openai/fallback"); }
        };
        client = new ChatLlmClient(RestClient.builder(), models, props,
                new OpenRouterProperties("", base + "/user", Duration.ofSeconds(3)),
                new GeminiProperties("fake-service-key", base + "/service", "gemini-main", "gemini-lite", Duration.ofSeconds(3)),
                new LlmProperties("gemini", "gemini-override", null, Map.of()), keys);
        client.pause = d -> {};
        logs.start();
        ((Logger) LoggerFactory.getLogger(ChatLlmClient.class)).addAppender(logs);
    }

    @AfterEach void stop() {
        if (server != null) server.stop(0);
        ((Logger) LoggerFactory.getLogger(ChatLlmClient.class)).detachAppender(logs);
    }

    LlmResult call(UserId user, Stage stage) {
        return ScopedValue.where(AiCaller.USER, user).call(() -> client.complete(LlmCall.json(stage, "system", "user")));
    }

    @Test void connectedCallerUsesOwnKeyModelTableAndCostWithoutLeakingContext() {
        var result = call(owner, Stage.COPY);
        assertThat(result.usage().model()).isEqualTo("google/COPY");
        assertThat(result.usage().costUsd()).isEqualByComparingTo("0.0123");
        assertThat(seen).containsExactly("/user/chat/completions Bearer fake-user-key google/COPY");
        assertThat(keys.used).containsExactly(owner);
        assertThat(AiCaller.USER.isBound()).isFalse();
        call(other, Stage.FACTS);
        client.complete(LlmCall.json(Stage.PHOTO, "system", "user"));
        assertThat(seen.subList(1, 3)).allMatch(s -> s.startsWith("/service/chat/completions Bearer fake-service-key"));
    }

    @ParameterizedTest @ValueSource(ints = {401, 402, 403})
    void rejectedUserKeyMarksAttentionThenUsesServiceAndNeverLogsResponseBody(int status) {
        userStatus = status;
        assertThat(call(owner, Stage.COPY).usage().model()).isEqualTo("gemini-override");
        assertThat(keys.attention).containsExactly(owner);
        assertThat(keys.used).isEmpty();
        assertThat(seen).hasSize(2);
        assertThat(seen.getLast()).startsWith("/service/");
        call(owner, Stage.COPY);
        assertThat(seen).hasSize(3);
        assertThat(seen.getLast()).startsWith("/service/");
        assertThat(logs.list).allSatisfy(e -> assertThat(e.getFormattedMessage()).doesNotContain("fake-user-key", "fake-service-key"));
    }

    @Test void failedUserKeyAttemptIsRecordedBeforeTheServiceAnswer() {
        userStatus = 402;
        var result = call(owner, Stage.COPY);
        // 사용자 키(OPENROUTER) 실패 줄이 먼저, 그다음 서비스 기본 AI(GEMINI)의 답
        assertThat(result.usages()).extracting(u -> u.model() + "@" + u.provider())
                .containsExactly("failed:google/COPY@OPENROUTER", "gemini-override@GEMINI");
        assertThat(result.failed()).singleElement().satisfies(u -> {
            assertThat(u.promptTokens()).isZero();
            assertThat(u.costUsd()).isNull();
        });
    }

    @Test void busyUserAttemptsAreAllRecordedBeforeTheServiceAnswer() {
        userStatus = 503;
        var result = call(owner, Stage.COPY);
        // 후보 둘 × 붐빔 재시도 둘 (HTTP 재시도는 한 시도 안)
        assertThat(result.failed()).extracting(u -> u.model() + "@" + u.provider()).containsExactly(
                "failed:google/COPY@OPENROUTER", "failed:openai/fallback@OPENROUTER",
                "failed:google/COPY@OPENROUTER", "failed:openai/fallback@OPENROUTER");
        assertThat(result.usage().provider()).isEqualTo("GEMINI");
    }

    @Test void rateLimitTriesOpenRouterFallbackWithoutChargingService() {
        userStatus = 429; fallbackWorks = true;
        assertThat(call(owner, Stage.REVIEW).usage().model()).isEqualTo("openai/fallback");
        assertThat(seen).hasSize(2).allMatch(s -> s.startsWith("/user/"));
        assertThat(keys.attention).isEmpty();
    }

    @Test void busyUserModelsKeepRetryPolicyThenServiceFinishesTheAd() {
        userStatus = 503;
        // 사용자 경로가 끝내 붐비면 광고를 실패시키지 않고 서비스 기본 AI로 이어 간다 (키 문제가 아니라 "확인 필요"는 아님)
        assertThat(call(owner, Stage.COPY).usage().model()).isEqualTo("gemini-override");
        // 후보 둘 × HTTP 재시도 둘 × 붐빔 재시도 둘, 그다음 서비스 한 번
        assertThat(seen).hasSize(9);
        assertThat(seen.subList(0, 8)).allMatch(s -> s.startsWith("/user/"));
        assertThat(seen.getLast()).startsWith("/service/");
        assertThat(keys.attention).isEmpty();
        assertThat(logs.list).allSatisfy(e -> assertThat(e.getFormattedMessage()).doesNotContain("fake-user-key"));
        assertThat(AiCaller.USER.isBound()).isFalse();
    }

    /** 한 사용자 키의 한도 초과(429) 쉬는 시간은 그 키에만. 다른 사용자, 바꾼 새 키는 그 모델을 그대로 부른다 */
    @Test void rateLimitOnOneUsersKeySkipsTheModelOnlyForThatKey() {
        keys.keys.put(other, new UserAiKeys.Key("other-user-key", "other-revision"));
        userStatus = 429; fallbackWorks = true;
        assertThat(call(owner, Stage.REVIEW).usage().model()).isEqualTo("openai/fallback");
        userStatus = 200;
        seen.clear();
        call(owner, Stage.REVIEW);
        assertThat(seen).containsExactly("/user/chat/completions Bearer fake-user-key openai/fallback");
        seen.clear();
        call(other, Stage.REVIEW);
        assertThat(seen).containsExactly("/user/chat/completions Bearer other-user-key google/REVIEW");
        seen.clear();
        keys.keys.put(owner, new UserAiKeys.Key("new-user-key", "new-revision"));
        call(owner, Stage.REVIEW);
        assertThat(seen).containsExactly("/user/chat/completions Bearer new-user-key google/REVIEW");
    }

    static class MemoryKeys implements UserAiKeys {
        final Map<UserId, Key> keys = new ConcurrentHashMap<>();
        final List<UserId> used = new ArrayList<>(), attention = new ArrayList<>();
        @Override public Optional<Key> openRouter(UserId user) { return Optional.ofNullable(keys.get(user)); }
        @Override public void needsAttention(UserId user, Key key) { attention.add(user); keys.remove(user); }
        @Override public void used(UserId user, Key key) { used.add(user); }
    }
}
