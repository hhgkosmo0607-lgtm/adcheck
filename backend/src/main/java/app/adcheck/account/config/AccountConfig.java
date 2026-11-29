package app.adcheck.account.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import app.adcheck.account.application.DeleteAccount;
import app.adcheck.account.application.AiConnections;
import app.adcheck.account.application.MonthlyCredits;
import app.adcheck.account.application.port.CreditStore;
import app.adcheck.account.application.port.AiConnectionStore;
import app.adcheck.account.application.port.AiOAuthStates;
import app.adcheck.account.application.port.OpenRouterOAuth;
import app.adcheck.account.application.port.CurrentUserCache;
import app.adcheck.account.application.port.LoginAccounts;
import app.adcheck.account.application.port.UserDataEraser;
import app.adcheck.account.application.port.UserFiles;
import app.adcheck.platform.security.CurrentUserResolver;
import app.adcheck.platform.storage.FileStorage;
import app.adcheck.shared.application.port.Clock;

/** 계정 삭제·제작 크레딧 포트와 기술 구현을 연결한다. */
@Configuration
public class AccountConfig {

    @Bean
    AiConnections aiConnections(AiConnectionStore connections, AiOAuthStates states, OpenRouterOAuth oauth) {
        return new AiConnections(connections, states, oauth);
    }

	@Bean
	CurrentUserCache currentUserCache(CurrentUserResolver users) {
		return users::forget;
	}

	@Bean
	UserFiles userFiles(FileStorage storage) {
		return id -> storage.deleteAll(id + "/");
	}

	@Bean
	DeleteAccount deleteAccount(UserDataEraser data, UserFiles files, LoginAccounts accounts, CurrentUserCache cache) {
		return new DeleteAccount(data, files, accounts, cache);
	}

	/** 제작 크레딧. shared의 OutputCredits로 page·ad·작업 대기열이 쓴다 */
	@Bean
	MonthlyCredits monthlyCredits(CreditStore store, CreditProperties props, Clock clock) {
		return new MonthlyCredits(store, props.monthly(), props.zone(), clock);
	}
}
