package app.briefly.platform.storage;

/** 비공개 파일 저장소. 경로는 항상 {userId}/... 로 시작한다. */
public interface FileStorage {

	void put(String path, byte[] bytes, String contentType);

	byte[] get(String path);

	void delete(String path);

	/** prefix(예: "{userId}/") 아래 파일을 모두 지운다. 계정 삭제에 쓴다. 저장소 전체(빈 prefix)는 지우지 않는다 */
	void deleteAll(String prefix);
}
