package app.briefly.shared.domain;

import static org.assertj.core.api.Assertions.*;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/** 위치 박스의 경계·중심·JSON 저장 모양을 확인한다. */
class PhotoFocusTest {
	@Test void centersAndJsonRoundTrip() {
		var focus = new PhotoFocus(0.25, 0.125, 0.5, 0.75);
		assertThat(focus.centerX()).isEqualTo(0.5);
		assertThat(focus.centerY()).isEqualTo(0.5);
		assertThat(new PhotoFocus(0, 0, 1, 1).centerX()).isEqualTo(0.5);
		var mapper = JsonMapper.builder().build();
		assertThat(mapper.readValue(mapper.writeValueAsString(focus), PhotoFocus.class)).isEqualTo(focus);
	}

	@Test void rejectsOutsideEmptyAndNonFiniteBoxes() {
		for (double[] box : new double[][] {
				{-0.1, 0, 0.5, 0.5}, {0, -0.1, 0.5, 0.5}, {1.1, 0, 0.5, 0.5},
				{0.8, 0, 0.5, 0.5}, {0, 0.8, 0.5, 0.5}, {0, 0, 0, 0.5}, {0, 0, 0.5, 0},
				{0, 0, -0.1, 0.5}, {0, 0, 0.5, 1.1}, {Double.NaN, 0, 0.5, 0.5},
				{0, Double.POSITIVE_INFINITY, 0.5, 0.5}, {0, 0, Double.NaN, 0.5},
				{0, 0, 0.5, Double.NEGATIVE_INFINITY} }) {
			assertThatThrownBy(() -> new PhotoFocus(box[0], box[1], box[2], box[3]))
					.isInstanceOf(IllegalArgumentException.class);
		}
	}
}
