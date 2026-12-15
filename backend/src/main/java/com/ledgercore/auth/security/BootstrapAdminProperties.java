package com.ledgercore.auth.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Optional first admin (C10), bound from {@code ledgercore.bootstrap-admin.*}. Both empty = disabled.
 * Never hard-coded: the values come from LEDGERCORE_BOOTSTRAP_ADMIN_EMAIL / _PASSWORD.
 */
@ConfigurationProperties("ledgercore.bootstrap-admin")
public record BootstrapAdminProperties(String email, String password) {

    public boolean isConfigured() {
        return hasText(email) || hasText(password);
    }

    private static boolean hasText(String s) {
        return s != null && !s.isBlank();
    }

    @Override
    public String toString() {
        return "BootstrapAdminProperties[email=" + email + ", password=***]";
    }
}
