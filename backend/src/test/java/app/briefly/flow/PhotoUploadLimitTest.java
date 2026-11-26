package app.briefly.flow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;

import app.briefly.platform.common.ApiErrors;
import app.briefly.support.ApiTest;
import app.briefly.support.IntegrationTest;

/** 직접 올리기 해상도와 크기 오류의 화면 안내를 검사한다. */
@IntegrationTest
class PhotoUploadLimitTest extends ApiTest {
	private static final String TOO_LARGE = "사진이 너무 커요. 한 장에 15MB까지 올릴 수 있어요";
	private static final String TOO_SMALL = "사진이 너무 작아요. 짧은 쪽이 400px 이상인 사진을 올려 주세요";

	@RestController
	static class SizeErrors {
		@GetMapping("/large") void large() { throw new MaxUploadSizeExceededException(15 * 1024 * 1024); }
		@GetMapping("/nested") void nested() {
			throw new MultipartException("크기 오류", new MaxUploadSizeExceededException(15 * 1024 * 1024));
		}
		@GetMapping("/broken") void broken() { throw new MultipartException("잘못된 요청"); }
	}

	@Test
	void largeAndNestedMultipartErrorsReturn413() throws Exception {
		var mvc = MockMvcBuilders.standaloneSetup(new SizeErrors()).setControllerAdvice(new ApiErrors()).build();
		for (String path : new String[] {"/large", "/nested"})
			mvc.perform(get(path)).andExpect(status().is(413)).andExpect(jsonPath("$.detail").value(TOO_LARGE));
		mvc.perform(get("/broken")).andExpect(status().isBadRequest());
	}

	/** 스프링 multipart 한도는 자료 문서(30MB)에 맞춰져 있어, 사진은 올리기 입력에서 15MB로 막는다 */
	@Test
	void photoOver15MbIsRejectedEvenThoughDocumentsMayBeLarger() throws Exception {
		User user = newUser();
		String product = createProduct(user, "큰 사진");
		var result = call(user, multipart("/api/products/" + product + "/photos")
				.file(new MockMultipartFile("file", "big.png", "image/png", new byte[15 * 1024 * 1024 + 1]))).andExpect(status().is(413));
		assertThat(json(result).path("detail").asString()).isEqualTo(TOO_LARGE);
	}

	@Test
	void productAndTopicRejectSmallPhotosAndAccept400px() throws Exception {
		User user = newUser();
		String product = createProduct(user, "사진 크기");
		String brand = json(getAs(user, "/api/products/{id}", product)).path("product").path("brandId").asString();
		for (String path : new String[] {"/api/products/" + product + "/photos", "/api/brands/" + brand + "/topic-photos"}) {
			for (int[] size : new int[][] {{399, 600}, {600, 399}}) {
				var result = call(user, multipart(path).file(photo(size[0], size[1]))).andExpect(status().isBadRequest());
				assertThat(json(result).path("detail").asString()).isEqualTo(TOO_SMALL);
			}
			call(user, multipart(path).file(photo(400, 600))).andExpect(status().isCreated());
		}
		// 로고는 작은 크기도 허용한다.
		call(user, multipart("/api/brands/" + brand + "/logo").file(photo(100, 100))).andExpect(status().isOk());
	}

	@Test
	void unreadableWebpSizeKeepsExistingUploadBehavior() throws Exception {
		User user = newUser();
		String product = createProduct(user, "WebP");
		call(user, multipart("/api/products/" + product + "/photos")
			.file(new MockMultipartFile("file", "p.webp", "image/webp", new byte[] {1, 2, 3})))
			.andExpect(status().isCreated());
	}

	private MockMultipartFile photo(int width, int height) throws Exception {
		var bytes = new ByteArrayOutputStream();
		ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), "png", bytes);
		return new MockMultipartFile("file", "photo.png", "image/png", bytes.toByteArray());
	}
}
