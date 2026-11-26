package app.briefly.catalog.domain;

import java.util.UUID;

/**
 * 사실 목록의 한 줄. AI는 브랜드 사실을 이 번호(code)로만 쓴다.
 *
 * @param evidence 근거. 없으면 이 사실을 핵심 메시지로 쓸 수 없다.
 */
public record BrandFact(UUID id, String code, String content, String evidence) {

}
