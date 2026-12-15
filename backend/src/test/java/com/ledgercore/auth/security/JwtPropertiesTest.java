package com.ledgercore.auth.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Base64;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

class JwtPropertiesTest {

    private static String key(int bytes) {
        return Base64.getEncoder().encodeToString(new byte[bytes]);
    }

    @Test
    void acceptsA256BitBase64Secret() {
        JwtProperties p = new JwtProperties(key(32), 15, "ledgercore");
        assertThat(p.secretBytes()).hasSize(32);
        assertThat(p.toString()).doesNotContain(key(32)).contains("***");
    }

    @Test
    void rejectsShortSecret() {
        assertThatThrownBy(() -> new JwtProperties(key(31), 15, "ledgercore"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("at least 32 bytes");
    }

    @Test
    void rejectsMissingOrNonBase64Secret() {
        assertThatThrownBy(() -> new JwtProperties(null, 15, "ledgercore")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new JwtProperties(" ", 15, "ledgercore")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new JwtProperties("replace-with-at-least-32-random-bytes-base64", 15, "ledgercore"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Base64");
    }

    @Test
    void rejectsTtlOutsideOneToSixtyMinutes() {
        assertThatThrownBy(() -> new JwtProperties(key(32), 0, "ledgercore")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new JwtProperties(key(32), 61, "ledgercore")).isInstanceOf(IllegalArgumentException.class);
    }

    @Configuration
    @EnableConfigurationProperties(JwtProperties.class)
    static class PropsConfig {
    }

    /** Startup itself fails with a short secret: the binding error stops the context. */
    @Test
    void contextFailsToStartWithShortSecret() {
        new ApplicationContextRunner()
                .withUserConfiguration(PropsConfig.class)
                .withPropertyValues("ledgercore.jwt.secret=" + key(16), "ledgercore.jwt.ttl-minutes=15",
                        "ledgercore.jwt.issuer=ledgercore")
                .run(ctx -> assertThat(ctx).hasFailed()
                        .getFailure().rootCause().hasMessageContaining("at least 32 bytes"));
    }

    @Test
    void contextStartsWithValidSecret() {
        new ApplicationContextRunner()
                .withUserConfiguration(PropsConfig.class)
                .withPropertyValues("ledgercore.jwt.secret=" + key(32), "ledgercore.jwt.ttl-minutes=15",
                        "ledgercore.jwt.issuer=ledgercore")
                .run(ctx -> assertThat(ctx).hasNotFailed().hasSingleBean(JwtProperties.class));
    }
}
