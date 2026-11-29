package app.adcheck.platform.storage;

import java.util.concurrent.TimeUnit;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.HandlerMapping;

import jakarta.servlet.http.HttpServletRequest;

/** 서명된 주소로만 열리는 파일. 로그인 없이 접근하므로 서명·만료를 반드시 확인한다. */
@RestController
public class PublicFileController {

	private static final String PREFIX = "/api/public/files/";

	private final FileStorage storage;
	private final SignedUrls signedUrls;

	public PublicFileController(FileStorage storage, SignedUrls signedUrls) {
		this.storage = storage;
		this.signedUrls = signedUrls;
	}

	@GetMapping(PREFIX + "**")
	ResponseEntity<byte[]> file(HttpServletRequest request, @RequestParam long exp, @RequestParam String sig) {
		String uri = (String) request.getAttribute(HandlerMapping.PATH_WITHIN_HANDLER_MAPPING_ATTRIBUTE);
		String path = uri.substring(PREFIX.length());
		if (!signedUrls.verify(path, exp, sig)) {
			return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
		}
		MediaType type = path.endsWith(".png") ? MediaType.IMAGE_PNG
				: path.endsWith(".webp") ? MediaType.parseMediaType("image/webp") : MediaType.IMAGE_JPEG;
		return ResponseEntity.ok().contentType(type)
				.cacheControl(CacheControl.maxAge(5, TimeUnit.MINUTES).cachePrivate())
				.body(storage.get(path));
	}
}
