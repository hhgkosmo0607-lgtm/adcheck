package app.adcheck.support;

import javax.sql.DataSource;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import app.adcheck.page.application.port.StockPhotos;

@TestConfiguration(proxyBeanMethods = false)
public class TestDatabaseConfig {

	@Bean
	@Primary
	StockPhotos testStockPhotos() {
		return new DemoStockPhotos();
	}

	@Bean
	DataSource dataSource() {
		return EmbeddedDatabase.forTests();
	}
}
