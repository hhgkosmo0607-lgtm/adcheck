package app.adcheck.page.domain;

/** 사실과 맞지 않아 뺀 글과 그 이유. */
public record Dropped(String text, String reason) {
}
