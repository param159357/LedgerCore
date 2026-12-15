package com.ledgercore.support;

import javax.sql.DataSource;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.datasource.SimpleDriverDataSource;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;

/**
 * Base class for integration tests against REAL PostgreSQL (never H2).
 * <p>
 * Singleton container pattern: one PostgreSQL container is started once per JVM and shared by
 * every test class; Testcontainers' Ryuk sidecar removes it when the JVM exits. Ledger tables are
 * append-only, so tests never clean up with DELETE/TRUNCATE: each test creates its own data.
 * <p>
 * The container runs the same {@code docker/postgres-init/01-roles.sh} as Docker Compose, so tests
 * see the same two roles as production (master plan C6.6):
 * <ul>
 *   <li>the application connects as {@code ledgercore_app} (restricted grants);</li>
 *   <li>Flyway connects as {@code ledgercore_owner} (owns the schema).</li>
 * </ul>
 * {@code @ServiceConnection} is deliberately NOT used: it would connect the application as the
 * container superuser and hide every privilege bug.
 */
@SpringBootTest
public abstract class IntegrationTestBase {

    protected static final String APP_ROLE = "ledgercore_app";
    protected static final String OWNER_ROLE = "ledgercore_owner";
    private static final String APP_PASSWORD = "app-test-pw";
    private static final String OWNER_PASSWORD = "owner-test-pw";

    protected static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine")
            .withDatabaseName("ledgercore")
            .withEnv("LEDGERCORE_DB_OWNER_PASSWORD", OWNER_PASSWORD)
            .withEnv("LEDGERCORE_DB_APP_PASSWORD", APP_PASSWORD)
            // Maven runs tests from backend/, so the repo-root script is one level up.
            .withCopyFileToContainer(
                    MountableFile.forHostPath("../docker/postgres-init/01-roles.sh", 0755),
                    "/docker-entrypoint-initdb.d/01-roles.sh");

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", () -> APP_ROLE);
        registry.add("spring.datasource.password", () -> APP_PASSWORD);
        registry.add("spring.flyway.user", () -> OWNER_ROLE);
        registry.add("spring.flyway.password", () -> OWNER_PASSWORD);
        registry.add("spring.flyway.placeholders.appRole", () -> APP_ROLE);
        // Redis is not part of the Day 1–7 test setup (its Testcontainer arrives on Day 8),
        // so keep its health indicator out of /actuator/health in tests.
        registry.add("management.health.redis.enabled", () -> "false");
        // A fresh random 256-bit JWT key per test JVM; never a committed secret.
        registry.add("ledgercore.jwt.secret", () -> JWT_SECRET);
        // BCrypt work factor 4 (the minimum) keeps registration fast in tests; production uses 12.
        registry.add("ledgercore.security.bcrypt-strength", () -> "4");
    }

    /** Base64 HS256 key used by the application under test (tests can forge tokens with it). */
    protected static final String JWT_SECRET = randomBase64Key();

    private static String randomBase64Key() {
        byte[] key = new byte[32];
        new java.security.SecureRandom().nextBytes(key);
        return java.util.Base64.getEncoder().encodeToString(key);
    }

    /** Raw connection as the application role: proves what the app's own privileges allow. */
    protected static DataSource appDataSource() {
        return dataSource(APP_ROLE, APP_PASSWORD);
    }

    /** JDBC URL of the shared test database. */
    protected static String jdbcUrl() {
        return POSTGRES.getJdbcUrl();
    }

    protected static String ownerPassword() {
        return OWNER_PASSWORD;
    }

    protected static String appPassword() {
        return APP_PASSWORD;
    }

    /** Raw connection as the schema owner (Flyway's role, and the admin bootstrap from Day 2). */
    protected static DataSource ownerDataSource() {
        return dataSource(OWNER_ROLE, OWNER_PASSWORD);
    }

    /**
     * Raw superuser connection. Use ONLY to simulate corruption a real attacker could not cause
     * through the app, e.g. {@code SET session_replication_role = replica} to disable triggers.
     */
    protected static DataSource superuserDataSource() {
        return dataSource(POSTGRES.getUsername(), POSTGRES.getPassword());
    }

    private static DataSource dataSource(String user, String password) {
        return new SimpleDriverDataSource(new org.postgresql.Driver(), POSTGRES.getJdbcUrl(), user, password);
    }
}
