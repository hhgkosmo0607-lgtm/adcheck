package app.adcheck.account.application.port;

import java.util.List;
import app.adcheck.account.domain.AiConnection;
import app.adcheck.shared.domain.UserId;

public interface AiConnectionStore {
    List<AiConnection> list(UserId user);
    void save(UserId user, String key);
    void delete(UserId user);
}
