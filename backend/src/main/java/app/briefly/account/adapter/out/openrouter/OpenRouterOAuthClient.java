package app.briefly.account.adapter.out.openrouter;

import java.net.http.HttpClient;
import java.util.Map;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.JsonNode;
import app.briefly.account.application.port.OpenRouterOAuth;
import app.briefly.account.domain.Pkce;
import app.briefly.platform.config.BrieflyProperties;
import app.briefly.platform.config.OpenRouterProperties;

/** PKCE 코드 교환. 외부 응답·원인 예외에는 키가 있을 수 있어 밖으로 전달하지 않는다. */
@Component
public class OpenRouterOAuthClient implements OpenRouterOAuth {
    private final OpenRouterProperties props;
    private final String callbackUrl;
    private final RestClient http;

    public OpenRouterOAuthClient(RestClient.Builder builder, OpenRouterProperties props, BrieflyProperties briefly) {
        this.props = props;
        this.callbackUrl = briefly.publicBaseUrl() + "/api/public/ai-connections/openrouter/callback";
        var factory = new JdkClientHttpRequestFactory(HttpClient.newHttpClient());
        factory.setReadTimeout(props.timeout());
        this.http = builder.clone().baseUrl(props.baseUrl()).requestFactory(factory).build();
    }

    @Override public String authorizeUrl(Pkce pkce) {
        return UriComponentsBuilder.fromUriString(props.authUrl()).queryParam("callback_url", callbackUrl)
                .queryParam("code_challenge", pkce.challenge()).queryParam("code_challenge_method", "S256")
                .queryParam("state", pkce.state()).queryParam("key_label", "Briefly").build().encode().toUriString();
    }

    @Override public String exchange(String code, String verifier) {
        try {
            JsonNode result = http.post().uri("/auth/keys").body(Map.of("code", code,
                    "code_verifier", verifier, "code_challenge_method", "S256")).retrieve().body(JsonNode.class);
            String key = result == null ? "" : result.path("key").asString("");
            if (key.isBlank()) throw new IllegalStateException();
            return key;
        } catch (RuntimeException e) {
            throw new IllegalStateException("OpenRouter 연결에 실패했어요. 다시 연결해 주세요.");
        }
    }
}
