package app.briefly.account.application.port;

import java.util.List;
import app.briefly.account.domain.AiConnection;
import app.briefly.shared.domain.UserId;

public interface AiConnectionStore {
    List<AiConnection> list(UserId user);
    void save(UserId user, String key);
    void delete(UserId user);
}
