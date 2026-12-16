package com.ledgercore.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import java.util.UUID;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SimpleDriverDataSource;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.ledgercore.auth.security.AdminBootstrapper;
import com.ledgercore.support.IntegrationTestBase;

/**
 * The admin bootstrap (C10) needs "no ADMIN exists yet", which the shared test database can't
 * guarantee. Each test therefore creates its OWN empty database in the same container, migrates it
 * with Flyway exactly like startup does, and runs the bootstrapper against it.
 */
class AdminBootstrapIT extends IntegrationTestBase {

    private final PasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private String dbUrl;

    @BeforeEach
    void freshDatabase() {
        String dbName = "bootstrap_" + UUID.randomUUID().toString().replace("-", "");
        new JdbcTemplate(superuserDataSource()).execute("CREATE DATABASE " + dbName + " OWNER " + OWNER_ROLE);
        new JdbcTemplate(superuserDataSource()).execute("GRANT CONNECT ON DATABASE " + dbName + " TO " + APP_ROLE);
        dbUrl = jdbcUrl().replaceFirst("/ledgercore(\\?|$)", "/" + dbName + "$1");
        Flyway.configure()
                .dataSource(dbUrl, OWNER_ROLE, ownerPassword())
                .placeholders(Map.of("appRole", APP_ROLE))
                .load()
                .migrate();
    }

    @Test
    void createsExactlyOneAdminAndIsIdempotent() {
        AdminBootstrapper bootstrapper = new AdminBootstrapper(dbUrl, OWNER_ROLE, ownerPassword(), encoder);

        assertThat(bootstrapper.bootstrap("Root@Example.com", "admin-password-1")).isTrue();
        // Second start (same or different email): nothing happens.
        assertThat(bootstrapper.bootstrap("root@example.com", "admin-password-1")).isFalse();
        assertThat(bootstrapper.bootstrap("other@example.com", "admin-password-2")).isFalse();

        JdbcTemplate db = owner();
        assertThat(db.queryForObject("SELECT count(*) FROM users WHERE role = 'ADMIN'", Integer.class)).isEqualTo(1);
        Map<String, Object> admin = db.queryForMap("SELECT email, password_hash, enabled FROM users WHERE role = 'ADMIN'");
        assertThat(admin.get("email")).isEqualTo("root@example.com");
        assertThat(admin.get("enabled")).isEqualTo(true);
        assertThat(encoder.matches("admin-password-1", (String) admin.get("password_hash"))).isTrue();

        // Day 3: exactly one ADMIN_BOOTSTRAPPED audit row (system actor), pointing at the admin.
        Map<String, Object> audit = db.queryForMap(
                "SELECT actor_user_id, entity_type, entity_id, details->>'email' AS email FROM audit_logs "
                        + "WHERE action = 'ADMIN_BOOTSTRAPPED'");
        assertThat(audit.get("actor_user_id")).isNull();
        assertThat(audit.get("entity_type")).isEqualTo("USER");
        assertThat(audit.get("entity_id")).isEqualTo(
                db.queryForObject("SELECT id FROM users WHERE role = 'ADMIN'", UUID.class));
        assertThat(audit.get("email")).isEqualTo("root@example.com");
    }

    @Test
    void refusesAnEmailAlreadyUsedByARegularUser() {
        owner().update("INSERT INTO users (id, email, password_hash, full_name) VALUES (?, 'taken@example.com', 'x', 'U')",
                UUID.randomUUID());
        AdminBootstrapper bootstrapper = new AdminBootstrapper(dbUrl, OWNER_ROLE, ownerPassword(), encoder);
        assertThatThrownBy(() -> bootstrapper.bootstrap("taken@example.com", "admin-password-1"))
                .isInstanceOf(IllegalStateException.class);
        assertThat(owner().queryForObject("SELECT count(*) FROM users WHERE role = 'ADMIN'", Integer.class)).isZero();
    }

    @Test
    void rejectsWeakConfiguration() {
        AdminBootstrapper bootstrapper = new AdminBootstrapper(dbUrl, OWNER_ROLE, ownerPassword(), encoder);
        assertThatThrownBy(() -> bootstrapper.bootstrap("not-an-email", "admin-password-1"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> bootstrapper.bootstrap("a@example.com", "short"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void appRoleCredentialsCannotBootstrap() {
        AdminBootstrapper withAppRole = new AdminBootstrapper(dbUrl, APP_ROLE, appPassword(), encoder);
        assertThatThrownBy(() -> withAppRole.bootstrap("x@example.com", "admin-password-1"))
                .rootCause().hasMessageContaining("permission denied for table users");
    }

    private JdbcTemplate owner() {
        return new JdbcTemplate(new SimpleDriverDataSource(new org.postgresql.Driver(), dbUrl, OWNER_ROLE, ownerPassword()));
    }
}
