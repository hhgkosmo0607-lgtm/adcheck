package app.adcheck.ad.domain.context;

/**
 * 새 값으로 바뀌어 더는 쓰지 않는 사실(이전 값). 글에 이 값이 나오면 검수에서 걸린다.
 *
 * @param old     이전 값이 된 사실
 * @param current 대신 쓰는 지금 사실. 지워졌으면 null
 */
public record RetiredFact(AdFact old, AdFact current) {
}
