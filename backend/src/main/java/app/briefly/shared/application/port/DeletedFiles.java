package app.briefly.shared.application.port;

import java.util.List;

/** DB 삭제가 끝난 뒤 폴더를 정리한다. 파일 실패는 기록하고 나머지 폴더도 계속 지운다. */
public interface DeletedFiles {
    void delete(List<String> prefixes);
}
