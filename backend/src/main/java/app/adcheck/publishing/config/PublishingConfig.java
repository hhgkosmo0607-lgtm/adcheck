package app.adcheck.publishing.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import app.adcheck.ad.application.api.PublishableAds;
import app.adcheck.catalog.application.api.BrandDirectory;
import app.adcheck.publishing.application.AutoPublisher;
import app.adcheck.publishing.application.InstagramService;
import app.adcheck.publishing.application.PostStatusForAds;
import app.adcheck.publishing.application.PublishHandler;
import app.adcheck.publishing.application.PublishService;
import app.adcheck.publishing.application.port.CardImageLinks;
import app.adcheck.publishing.application.port.IgAccountStore;
import app.adcheck.publishing.application.port.InstagramGateway;
import app.adcheck.publishing.application.port.OAuthStateStore;
import app.adcheck.publishing.application.port.PostNotifier;
import app.adcheck.publishing.application.port.PostStore;
import app.adcheck.publishing.application.port.TokenVault;
import app.adcheck.shared.application.port.JobScheduler;
import app.adcheck.shared.application.port.UnitOfWork;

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
