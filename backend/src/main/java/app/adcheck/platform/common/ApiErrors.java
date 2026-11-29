package app.adcheck.platform.common;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;

import app.adcheck.shared.domain.error.BadRequestException;
import app.adcheck.shared.domain.error.ConflictException;
import app.adcheck.shared.domain.error.NotFoundException;

/** 화면에 보여줄 수 있는 한국어 오류 메시지를 ProblemDetail로 돌려준다. */
@RestControllerAdvice
public class ApiErrors {

	@ExceptionHandler(MaxUploadSizeExceededException.class)
	ProblemDetail tooLarge(MaxUploadSizeExceededException e, HttpServletRequest request) {
		return tooLarge(request);
	}

	@ExceptionHandler(MultipartException.class)
	ProblemDetail multipart(MultipartException e, HttpServletRequest request) {
		for (Throwable cause = e; cause != null; cause = cause.getCause()) {
			String name = cause.getClass().getSimpleName();
			if (cause instanceof MaxUploadSizeExceededException || name.equals("SizeLimitExceededException")
					|| name.equals("FileSizeLimitExceededException")) return tooLarge(request);
		}
		return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
				document(request) ? "문서를 읽지 못했어요. 파일을 다시 골라 주세요" : "사진을 읽지 못했어요. 파일을 다시 골라 주세요");
	}

	/** 사진은 15MB, 자료 문서는 30MB까지 받는다. 어느 쪽인지는 올린 주소로 가린다 */
	private static ProblemDetail tooLarge(HttpServletRequest request) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.CONTENT_TOO_LARGE,
				document(request) ? "문서가 너무 커요. 30MB까지 올릴 수 있어요" : "사진이 너무 커요. 한 장에 15MB까지 올릴 수 있어요");
	}

	private static boolean document(HttpServletRequest request) {
		String path = request == null ? null : request.getRequestURI();
		return path != null && path.endsWith("/documents");
	}

	@ExceptionHandler(NotFoundException.class)
	ProblemDetail notFound(NotFoundException e) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
	}

	@ExceptionHandler(BadRequestException.class)
	ProblemDetail badRequest(BadRequestException e) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
	}

	@ExceptionHandler(ConflictException.class)
	ProblemDetail conflict(ConflictException e) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
	}

	@ExceptionHandler(MethodArgumentNotValidException.class)
	ProblemDetail invalid(MethodArgumentNotValidException e) {
		var first = e.getBindingResult().getFieldErrors().stream().findFirst();
		String detail = first.map(f -> f.getField() + ": " + f.getDefaultMessage()).orElse("입력값을 확인해주세요");
		return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, detail);
	}
}
