package app.adcheck.catalog.application;

import java.util.UUID;
import app.adcheck.catalog.application.port.BrandDataEraser;
import app.adcheck.shared.application.port.DeletedFiles;
import app.adcheck.shared.domain.UserId;

/** DB 삭제가 커밋된 다음 저장소 파일을 지운다. */
public class DeleteBrand {
    private final BrandDataEraser data;
    private final DeletedFiles files;

    public DeleteBrand(BrandDataEraser data, DeletedFiles files) {
        this.data = data;
        this.files = files;
    }

    public void delete(UserId user, UUID id) {
        files.delete(data.erase(user, id));
    }
}
