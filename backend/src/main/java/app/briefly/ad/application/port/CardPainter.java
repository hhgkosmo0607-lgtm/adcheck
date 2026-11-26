package app.briefly.ad.application.port;
import java.util.List;
import java.util.Map;
import app.briefly.ad.domain.render.CardDesign;
import app.briefly.ad.domain.render.RenderInput;
/** 카드 그리기·검사. 그릴 수 없으면 RenderException. */
public interface CardPainter {
	List<byte[]> render(RenderInput in);
	Designed renderDesigned(RenderInput in, CardDesign design);
	public record Designed(List<byte[]> jpegs, Map<Integer, List<String>> problems) {

		public boolean ok() {
			return problems.isEmpty();
		}
	}
}
