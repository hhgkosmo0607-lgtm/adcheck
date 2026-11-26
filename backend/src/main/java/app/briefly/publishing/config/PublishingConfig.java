package app.briefly.publishing.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import app.briefly.ad.application.api.PublishableAds;
import app.briefly.catalog.application.api.BrandDirectory;
import app.briefly.publishing.application.AutoPublisher;
import app.briefly.publishing.application.InstagramService;
import app.briefly.publishing.application.PostStatusForAds;
import app.briefly.publishing.application.PublishHandler;
import app.briefly.publishing.application.PublishService;
import app.briefly.publishing.application.port.CardImageLinks;
import app.briefly.publishing.application.port.IgAccountStore;
import app.briefly.publishing.application.port.InstagramGateway;
import app.briefly.publishing.application.port.OAuthStateStore;
import app.briefly.publishing.application.port.PostNotifier;
import app.briefly.publishing.application.port.PostStore;
import app.briefly.publishing.application.port.TokenVault;
import app.briefly.shared.application.port.JobScheduler;
import app.briefly.shared.application.port.UnitOfWork;

@Configuration
public class PublishingConfig {
	@Bean
	InstagramService instagramService(InstagramGateway client, OAuthStateStore states,
			IgAccountStore accounts, BrandDirectory brands, TokenVault vault) {
		return new InstagramService(client, states, accounts, brands, vault);
	}

	@Bean
	PublishService publishService(PublishableAds ads, IgAccountStore accounts, PostStore posts, JobScheduler jobs, UnitOfWork work) {
		return new PublishService(ads, accounts, posts, jobs, work);
	}

	@Bean
	PublishHandler publishHandler(PublishService service, InstagramService instagram,
			InstagramGateway client, IgAccountStore accounts, PostStore posts, CardImageLinks links, PostNotifier notifier) {
		return new PublishHandler(service, instagram, client, accounts, posts, links, notifier);
	}

	@Bean
	AutoPublisher autoPublisher(IgAccountStore accounts, PublishableAds ads, PublishService publish) {
		return new AutoPublisher(accounts, ads, publish);
	}

	@Bean
	PostStatusForAds postStatusForAds(PostStore posts) {
		return new PostStatusForAds(posts);
	}
}
