package app.adcheck.page.adapter.out.render;

import java.util.ArrayList;
import java.util.List;

/** 긴 상세페이지를 구역 경계에서 자를 자리를 정한다. */
final class DetailSlices {

	private DetailSlices() {
	}

	/** 자른 한 장의 위·아래 (px) */
	record Slice(int top, int bottom) {
		int height() {
			return bottom - top;
		}
	}

	/**
	 * 구역을 위에서부터 묶어 한 장이 max 높이를 넘지 않게 한다. 구역 하나가 max보다 길면 그 구역만으로 한 장을 만든다
	 * (구역 가운데를 자르지 않는다).
	 *
	 * @param bottoms 구역마다 아래 끝의 위치 (위에서부터, px)
	 */
	static List<Slice> cut(List<Integer> bottoms, int max) {
		var out = new ArrayList<Slice>();
		int top = 0;
		int last = 0;
		for (int bottom : bottoms) {
			if (bottom <= last) continue;
			if (bottom - top > max && last > top) {
				out.add(new Slice(top, last));
				top = last;
			}
			last = bottom;
		}
		if (last > top) out.add(new Slice(top, last));
		return out;
	}
}
