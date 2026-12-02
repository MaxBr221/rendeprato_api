package br.com.rendeprato.api.test;

import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * Base reutilizavel com container singleton de PostgreSQL 16 (mesma imagem do docker-compose.yml)
 * preservando o cache de ApplicationContext do Spring Test entre multiplas subclasses.
 */
@ActiveProfiles("postgres-test")
@EnabledIf("isDockerAvailable")
public abstract class AbstractPostgresIntegrationTest {

    @ServiceConnection
    @SuppressWarnings("resource")
    protected static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("rendeprato_test")
            .withUsername("rendeprato")
            .withPassword("rendeprato");

    static {
        if (isDockerAvailable()) {
            POSTGRES.start();
        }
    }

    static boolean isDockerAvailable() {
        try {
            return DockerClientFactory.instance().isDockerAvailable();
        } catch (Throwable ex) {
            return false;
        }
    }
}
