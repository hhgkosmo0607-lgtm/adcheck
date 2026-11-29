package app.adcheck.ad.adapter.out.render;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import com.microsoft.playwright.Page;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import app.adcheck.ad.domain.render.RenderInput;

/** 사진에서 자동 카드 색을 뽑는다. 사진 하나만 띄운 페이지를 열어 캔버스로 색을 읽는다. */
final class PhotoPalette {
	private static final Logger log = LoggerFactory.getLogger(CardRenderer.class);

	private PhotoPalette() {
	}

	/** 사진에서 눈에 띄는 색을 뽑아 어두운 배경색(#RRGGBB)으로. 색이 없는 사진(흑백·흰 배경뿐)이면 null. */
	static final String PALETTE = """
			async () => {
			  const img = document.querySelector('img');
			  await img.decode();
			  const n = 40, c = document.createElement('canvas');
			  c.width = n; c.height = n;
			  const g = c.getContext('2d', { willReadFrequently: true });
			  g.drawImage(img, 0, 0, n, n);
			  const d = g.getImageData(0, 0, n, n).data;
			  let r = 0, gg = 0, b = 0, w = 0;
			  for (let i = 0; i < d.length; i += 4) {
			    const R = d[i], G = d[i + 1], B = d[i + 2];
			    const mx = Math.max(R, G, B), mn = Math.min(R, G, B);
			    const l = (mx + mn) / 510;
			    if (l > 0.9 || l < 0.05) continue;
			    const s = mx === mn ? 0 : (mx - mn) / (255 - Math.abs(mx + mn - 255));
			    const wt = s * s + 0.01;
			    r += R * wt; gg += G * wt; b += B * wt; w += wt;
			  }
			  if (w < 0.5) return null;
			  const R = r / w / 255, G = gg / w / 255, B = b / w / 255;
			  const mx = Math.max(R, G, B), mn = Math.min(R, G, B);
			  let h = 0, s = 0;
			  if (mx !== mn) {
			    const dd = mx - mn;
			    s = dd / (1 - Math.abs(mx + mn - 1));
			    h = mx === R ? ((G - B) / dd) % 6 : mx === G ? (B - R) / dd + 2 : (R - G) / dd + 4;
			    h *= 60; if (h < 0) h += 360;
			  }
			  s = Math.min(s, 0.5);
			  if (s < 0.08) return null;
			  const L = 0.22, C = (1 - Math.abs(2 * L - 1)) * s, X = C * (1 - Math.abs((h / 60) % 2 - 1)), m = L - C / 2;
			  const [r1, g1, b1] = h < 60 ? [C, X, 0] : h < 120 ? [X, C, 0] : h < 180 ? [0, C, X] : h < 240 ? [0, X, C] : h < 300 ? [X, 0, C] : [C, 0, X];
			  const hx = v => Math.round((v + m) * 255).toString(16).padStart(2, '0');
			  return '#' + hx(r1) + hx(g1) + hx(b1);
			}
			""";

	static String from(Page page, Map<String, RenderInput.Image> files, RenderInput.Image photo) {
		try {
			files.put("/palette/photo", photo);
			files.put("/palette.html", new RenderInput.Image(
					"<!doctype html><html><body><img src=\"/palette/photo\"></body></html>".getBytes(StandardCharsets.UTF_8),
					"text/html; charset=utf-8"));
			page.navigate(CardHtml.ORIGIN + "/palette.html");
			Object v = page.evaluate(PALETTE);
			return v instanceof String str && str.matches("#[0-9a-fA-F]{6}") ? str : null;
		} catch (RuntimeException e) {
			log.warn("사진에서 색을 뽑지 못해 기본 색을 씁니다: {}", e.getMessage());
			return null;
		}
	}
}
