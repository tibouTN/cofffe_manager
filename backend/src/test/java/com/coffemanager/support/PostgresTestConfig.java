package com.coffemanager.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * One place that says "tests use a real, throwaway PostgreSQL 17". Test classes pull it in
 * with @Import(PostgresTestConfig.class). @ServiceConnection tells Spring to point the
 * datasource at this container automatically.
 */
@TestConfiguration(proxyBeanMethods = false)
public class PostgresTestConfig {

	@Bean
	@ServiceConnection
	PostgreSQLContainer postgres() {
		return new PostgreSQLContainer("postgres:17-alpine");
	}
}
