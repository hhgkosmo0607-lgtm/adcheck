package app.adcheck.ad.application.content;

import java.util.UUID;

/** 저장한 새 버전 번호. */
public record Saved(UUID contentId, int version) implements EditResult {}
