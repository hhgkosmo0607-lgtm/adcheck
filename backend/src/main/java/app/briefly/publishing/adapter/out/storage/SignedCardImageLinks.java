package app.briefly.publishing.adapter.out.storage;

import java.time.Duration;

import org.springframework.stereotype.Component;

import app.briefly.platform.storage.SignedUrls;
import app.briefly.publishing.application.port.CardImageLinks;

@Component
public class SignedCardImageLinks implements CardImageLinks {
	private final SignedUrls urls;
	public SignedCardImageLinks(SignedUrls urls) {
		this.urls = urls;
	}

	public String publicUrl(String path, Duration duration) {
		return urls.publicUrl(path, duration);
	}
}
