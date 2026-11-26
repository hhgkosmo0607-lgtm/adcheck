package app.briefly.account.adapter.in.web;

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
import app.briefly.account.application.AiConnections;
import app.briefly.account.domain.AiConnection;
import app.briefly.account.domain.AiReturnTo;
import app.briefly.platform.config.BrieflyProperties;
import app.briefly.platform.config.OpenRouterProperties;
import app.briefly.shared.domain.UserId;
import app.briefly.shared.domain.ai.AiCaller;

@RestController
public class AiConnectionController {
    private final AiConnections connections;
    private final BrieflyProperties briefly;
    private final OpenRouterProperties openrouter;

    public AiConnectionController(AiConnections connections, BrieflyProperties briefly, OpenRouterProperties openrouter) {
        this.connections = connections; this.briefly = briefly; this.openrouter = openrouter;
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
        var location = UriComponentsBuilder.fromUriString(result.returnTo().url(briefly.webOrigin(), openrouter.appReturnUrl()))
                .queryParam("result", result.result()).queryParam("message", result.message()).build().encode().toUri();
        return ResponseEntity.status(HttpStatus.FOUND).location(location).build();
    }
}
