package app.briefly.account.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import app.briefly.account.application.DeleteAccount;
import app.briefly.account.application.AiConnections;
import app.briefly.account.application.port.AiConnectionStore;
import app.briefly.account.application.port.AiOAuthStates;
import app.briefly.account.application.port.OpenRouterOAuth;
import app.briefly.account.application.port.CurrentUserCache;
import app.briefly.account.application.port.LoginAccounts;
import app.briefly.account.application.port.UserDataEraser;
import app.briefly.account.application.port.UserFiles;
import app.briefly.platform.security.CurrentUserResolver;
import app.briefly.platform.storage.FileStorage;

/** 계정 삭제 포트와 기술 구현을 연결한다. */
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
}
