package com.ledgercore.auth.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * On startup, creates the first ADMIN if {@code LEDGERCORE_BOOTSTRAP_ADMIN_EMAIL} and
 * {@code LEDGERCORE_BOOTSTRAP_ADMIN_PASSWORD} are set (C10). Uses the Flyway (owner) credentials,
 * never the application pool. Setting only one of the two is a configuration error and stops startup.
 */
@Component
public class AdminBootstrapRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrapRunner.class);

    private final BootstrapAdminProperties properties;
    private final PasswordEncoder passwordEncoder;
    private final String jdbcUrl;
    private final String ownerUser;
    private final String ownerPassword;

    public AdminBootstrapRunner(BootstrapAdminProperties properties, PasswordEncoder passwordEncoder,
                                @Value("${spring.datasource.url}") String jdbcUrl,
                                @Value("${spring.flyway.user}") String ownerUser,
                                @Value("${spring.flyway.password}") String ownerPassword) {
        this.properties = properties;
        this.passwordEncoder = passwordEncoder;
        this.jdbcUrl = jdbcUrl;
        this.ownerUser = ownerUser;
        this.ownerPassword = ownerPassword;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!properties.isConfigured()) {
            log.debug("No bootstrap admin configured");
            return;
        }
        new AdminBootstrapper(jdbcUrl, ownerUser, ownerPassword, passwordEncoder)
                .bootstrap(properties.email(), properties.password());
    }
}
