package app.adcheck.account.adapter.in.web;

import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;
import app.adcheck.account.application.AiConnections;
import app.adcheck.account.domain.AiConnection;
import app.adcheck.account.domain.AiReturnTo;
import app.adcheck.platform.config.AdcheckProperties;
import app.adcheck.platform.config.OpenRouterProperties;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.ai.AiCaller;

@RestController
public class AiConnectionController {
    private final AiConnections connections;
    private final AdcheckProperties adcheck;
    private final OpenRouterProperties openrouter;

    public AiConnectionController(AiConnections connections, AdcheckProperties adcheck, OpenRouterProperties openrouter) {
        this.connections = connections; this.adcheck = adcheck; this.openrouter = openrouter;
    }

    public record AiConnectUrl(String url) { }

    @PostMapping("/api/ai-connections/openrouter/connect")
    AiConnectUrl aiConnectionStart(UserId user, @RequestParam(defaultValue = "WEB") AiReturnTo returnTo) {
        return new AiConnectUrl(connections.start(user, returnTo));
    }

    @GetMapping("/api/ai-connections")
    List<AiConnection> aiConnectionsList(UserId user) { return connections.list(user); }

    @DeleteMapping("/api/ai-connections/openrouter")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void aiConnectionDelete(UserId user) { connections.disconnect(user); }

    @GetMapping("/api/public/ai-connections/openrouter/callback")
    @ResponseStatus(HttpStatus.FOUND)
    ResponseEntity<Void> aiConnectionCallback(@RequestParam(required = false) String code,
            @RequestParam(required = false) String state, @RequestParam(required = false) String error) {
        var result = connections.finish(code, state, error, AiCaller.current().orElse(null));
        var location = UriComponentsBuilder.fromUriString(result.returnTo().url(adcheck.webOrigin(), openrouter.appReturnUrl()))
                .queryParam("result", result.result()).queryParam("message", result.message()).build().encode().toUri();
        return ResponseEntity.status(HttpStatus.FOUND).location(location).build();
    }
}
