package app.briefly.page.domain;

import java.util.List;

/** 글에서 쓰면 안 되는 낱말을 찾는다 (질병·치료 표현처럼 다른 곳의 목록을 빌릴 때). */
@FunctionalInterface
public interface TermFinder {

	List<String> find(String text);

	TermFinder NONE = text -> List.of();
}
