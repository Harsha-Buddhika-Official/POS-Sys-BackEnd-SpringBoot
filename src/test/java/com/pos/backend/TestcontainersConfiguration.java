package com.pos.backend;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.containers.JdbcDatabaseContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

// Starts a throw-away PostgreSQL in Docker for the tests.
// @ServiceConnection makes Spring use THIS database instead of the one in application.yml,
// so the real "pos" database is never touched.
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    @Bean
    @ServiceConnection
    public JdbcDatabaseContainer<?> postgresContainer() {
        return new PostgreSQLContainer("postgres:15-alpine");   // same major version as your real database
    }
}