package app.briefly.ad.application.request;

import java.util.UUID;
import app.briefly.ad.application.port.RequestDataEraser;
import app.briefly.shared.application.port.DeletedFiles;
import app.briefly.shared.domain.UserId;

/** DB 삭제가 커밋된 다음 저장소 파일을 지운다. */
public class DeleteRequest {
    private final RequestDataEraser data;
    private final DeletedFiles files;

    public DeleteRequest(RequestDataEraser data, DeletedFiles files) {
        this.data = data;
        this.files = files;
    }

    public void delete(UserId user, UUID id) {
        files.delete(data.erase(user, id));
    }
}
