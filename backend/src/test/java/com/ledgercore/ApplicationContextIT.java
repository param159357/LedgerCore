package com.ledgercore;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import com.ledgercore.support.IntegrationTestBase;

/**
 * Day 1 foundation checks against real PostgreSQL 16 in Testcontainers:
 * the context starts, Flyway runs as the owner, the application runs as the restricted app role,
 * health is UP and public, and everything else needs a token.
 */
@AutoConfigureMockMvc
class ApplicationContextIT extends IntegrationTestBase {

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private Flyway flyway;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void applicationConnectsAsRestrictedAppRole() {
        String currentUser = jdbc.queryForObject("SELECT current_user", String.class);
        assertThat(currentUser).isEqualTo(APP_ROLE);
    }

    @Test
    void flywayRunsAsSchemaOwnerAndNotThroughTheAppPool() throws Exception {
        DataSource flywayDataSource = flyway.getConfiguration().getDataSource();
        assertThat(flywayDataSource).isNotSameAs(dataSource);
        assertThat(currentUser(flywayDataSource)).isEqualTo(OWNER_ROLE);
        // Flyway really executed during startup: info() reads the state it just validated.
        assertThat(flyway.info()).isNotNull();
    }

    @Test
    void lockTimeoutIsSetOnEveryPooledConnection() {
        String lockTimeout = jdbc.queryForObject("SHOW lock_timeout", String.class);
        assertThat(lockTimeout).isEqualTo("5s");
    }

    @Test
    void rolesMatchTheInitScript() {
        // Neither project role is a superuser, and the owner owns the database.
        assertThat(jdbc.queryForObject(
                "SELECT bool_or(rolsuper) FROM pg_roles WHERE rolname IN (?, ?)", Boolean.class, APP_ROLE, OWNER_ROLE))
                .isFalse();
        assertThat(jdbc.queryForObject(
                "SELECT pg_get_userbyid(datdba) FROM pg_database WHERE datname = current_database()", String.class))
                .isEqualTo(OWNER_ROLE);
        // Only the owner may create objects in the public schema; the app may only use it.
        assertThat(hasSchemaPrivilege(OWNER_ROLE, "CREATE")).isTrue();
        assertThat(hasSchemaPrivilege(APP_ROLE, "CREATE")).isFalse();
        assertThat(hasSchemaPrivilege(APP_ROLE, "USAGE")).isTrue();
    }

    @Test
    void healthEndpointIsPublicAndUp() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void protectedEndpointsRequireAToken() throws Exception {
        mockMvc.perform(get("/api/v1/accounts")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/actuator/metrics")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/actuator/prometheus")).andExpect(status().isUnauthorized());
    }

    @Test
    void flywayAppliedTheMigrations() {
        assertThat(jdbc.queryForList(
                "SELECT to_regclass(t)::text FROM unnest(ARRAY['public.users', 'public.accounts', "
                        + "'public.transactions', 'public.journal_entries', 'public.audit_logs']) "
                        + "WITH ORDINALITY AS x(t, n) ORDER BY n",
                String.class)).containsExactly("users", "accounts", "transactions", "journal_entries", "audit_logs");
    }

    private Boolean hasSchemaPrivilege(String role, String privilege) {
        return jdbc.queryForObject("SELECT has_schema_privilege(?, 'public', ?)", Boolean.class, role, privilege);
    }

    private static String currentUser(DataSource ds) throws Exception {
        try (Connection c = ds.getConnection(); Statement s = c.createStatement();
             ResultSet rs = s.executeQuery("SELECT current_user")) {
            rs.next();
            return rs.getString(1);
        }
    }
}
