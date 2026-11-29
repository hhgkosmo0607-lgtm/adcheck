package app.adcheck.platform.config;

import org.springdoc.core.utils.SpringDocUtils;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import app.adcheck.shared.domain.UserId;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;

/** 화면 타입 자동 생성의 원본 문서 (/v3/api-docs). */
@Configuration
public class OpenApiConfig {

	static {
		// UserId는 로그인 토큰에서 채우는 값이라 API 파라미터가 아니다
		SpringDocUtils.getConfig().addRequestWrapperToIgnore(UserId.class);
	}

	@Bean
	OpenAPI adcheckOpenApi() {
		return new OpenAPI()
				.info(new Info().title("AdCheck API").version("v1"))
				.components(new Components().addSecuritySchemes("supabase",
						new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")))
				.addSecurityItem(new SecurityRequirement().addList("supabase"));
	}
}
