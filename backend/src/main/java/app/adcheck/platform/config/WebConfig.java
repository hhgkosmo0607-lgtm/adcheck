package app.adcheck.platform.config;

import java.util.List;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import app.adcheck.platform.security.CurrentUserResolver;

@Configuration
public class WebConfig implements WebMvcConfigurer {

	private final CurrentUserResolver currentUserResolver;

	public WebConfig(CurrentUserResolver currentUserResolver) {
		this.currentUserResolver = currentUserResolver;
	}

	@Override
	public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
		resolvers.add(currentUserResolver);
	}
}
