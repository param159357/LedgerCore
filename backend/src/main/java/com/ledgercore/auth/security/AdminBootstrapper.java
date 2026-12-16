package com.ledgercore.auth.security;

import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;

import com.ledgercore.user.EmailNormalizer;

/**
 * Creates the first ADMIN (master plan C10).
 * <p>
 * The app role can't INSERT {@code users.role} (C6.6), so this is the ONE runtime use of the owner
 * credentials: a short-lived single connection, one transaction, then the connection is closed.
 * <ol>
 *   <li>{@code pg_advisory_xact_lock}: two instances starting together can't both create an admin.</li>
 *   <li>If any ADMIN already exists, do nothing (idempotent across restarts).</li>
 *   <li>Insert the admin with a BCrypt hash from the application's {@link PasswordEncoder}.</li>
 *   <li>Write the {@code ADMIN_BOOTSTRAPPED} audit row (actor NULL = the system) in the SAME
 *       transaction, so an admin can't exist without its audit trail.</li>
 * </ol>
 */
public class AdminBootstrapper {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrapper.class);

    /** Arbitrary constant key for the advisory lock that serialises bootstraps. */
    private static final long BOOTSTRAP_LOCK_KEY = 0x4C43_4144_4D49_4EL; // "LCADMIN"

    static final int MIN_PASSWORD_LENGTH = 10;
    static final int MAX_PASSWORD_BYTES = 72; // BCrypt only uses the first 72 bytes

    private final String jdbcUrl;
    private final String ownerUser;
    private final String ownerPassword;
    private final PasswordEncoder passwordEncoder;

    public AdminBootstrapper(String jdbcUrl, String ownerUser, String ownerPassword, PasswordEncoder passwordEncoder) {
        this.jdbcUrl = Objects.requireNonNull(jdbcUrl, "jdbcUrl");
        this.ownerUser = Objects.requireNonNull(ownerUser, "ownerUser");
        this.ownerPassword = Objects.requireNonNull(ownerPassword, "ownerPassword");
        this.passwordEncoder = Objects.requireNonNull(passwordEncoder, "passwordEncoder");
    }

    /**
     * @return {@code true} if an admin was created, {@code false} if one already existed
     * @throws IllegalArgumentException if the email or password is unusable
     * @throws IllegalStateException    if the email already belongs to a non-admin user
     */
    public boolean bootstrap(String rawEmail, String password) {
        String email = EmailNormalizer.normalize(rawEmail);
        validate(email, password);
        String passwordHash = passwordEncoder.encode(password);

        SingleConnectionDataSource ownerDs = new SingleConnectionDataSource(jdbcUrl, ownerUser, ownerPassword, true);
        try {
            JdbcTemplate jdbc = new JdbcTemplate(ownerDs);
            TransactionTemplate tx = new TransactionTemplate(new DataSourceTransactionManager(ownerDs));
            Boolean created = tx.execute(status -> {
                jdbc.queryForObject("SELECT pg_advisory_xact_lock(?)", Object.class, BOOTSTRAP_LOCK_KEY);
                Boolean adminExists = jdbc.queryForObject(
                        "SELECT EXISTS (SELECT 1 FROM users WHERE role = 'ADMIN')", Boolean.class);
                if (Boolean.TRUE.equals(adminExists)) {
                    return false;
                }
                Boolean emailTaken = jdbc.queryForObject(
                        "SELECT EXISTS (SELECT 1 FROM users WHERE lower(email) = ?)", Boolean.class, email);
                if (Boolean.TRUE.equals(emailTaken)) {
                    throw new IllegalStateException(
                            "Bootstrap admin email is already registered as a regular user; choose another email");
                }
                UUID adminId = UUID.randomUUID();
                jdbc.update("""
                        INSERT INTO users (id, email, password_hash, full_name, role)
                        VALUES (?, ?, ?, ?, 'ADMIN')
                        """, adminId, email, passwordHash, "Administrator");
                jdbc.update("""
                        INSERT INTO audit_logs (actor_user_id, action, entity_type, entity_id, details)
                        VALUES (NULL, 'ADMIN_BOOTSTRAPPED', 'USER', ?, jsonb_build_object('email', ?::text))
                        """, adminId, email);
                return true;
            });
            if (Boolean.TRUE.equals(created)) {
                log.info("Bootstrap admin created");
            } else {
                log.info("Bootstrap admin skipped: an ADMIN already exists");
            }
            return Boolean.TRUE.equals(created);
        } finally {
            ownerDs.destroy();
        }
    }

    private static void validate(String email, String password) {
        if (email == null || email.isBlank() || !email.contains("@") || email.length() > 254) {
            throw new IllegalArgumentException("LEDGERCORE_BOOTSTRAP_ADMIN_EMAIL is not a valid email");
        }
        if (password == null || password.length() < MIN_PASSWORD_LENGTH
                || password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            throw new IllegalArgumentException(
                    "LEDGERCORE_BOOTSTRAP_ADMIN_PASSWORD must be at least 10 characters and at most 72 bytes");
        }
    }
}
