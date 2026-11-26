package app.briefly.platform.config;

import static org.assertj.core.api.Assertions.assertThat;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

class OpenRouterPropertiesTest {
    @Test void bindsOAuthSettingsAndKeepsDefaultsWithoutPrintingKey() {
        var source = new MapConfigurationPropertySource(Map.of(
                "briefly.openrouter.api-key", "fake-config-key",
                "briefly.openrouter.auth-url", "http://127.0.0.1/auth"));
        var props = new Binder(source).bind("briefly.openrouter", Bindable.of(OpenRouterProperties.class)).get();
        assertThat(props.authUrl()).isEqualTo("http://127.0.0.1/auth");
        assertThat(props.baseUrl()).isEqualTo("https://openrouter.ai/api/v1");
        assertThat(props.appReturnUrl()).isEqualTo("briefly://ai/account/ai");
        assertThat(props.timeout()).isEqualTo(Duration.ofSeconds(120));
        assertThat(props.toString()).doesNotContain("fake-config-key");
    }
}
