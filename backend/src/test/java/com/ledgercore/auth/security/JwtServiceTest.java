package com.ledgercore.auth.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidationException;

import com.ledgercore.user.User;

/** Round trip through the real encoder/decoder beans from {@link SecurityConfig}, without Spring. */
class JwtServiceTest {

    private final SecurityConfig config = new SecurityConfig();
    private final JwtProperties props = new JwtProperties(
            Base64.getEncoder().encodeToString("0123456789abcdef0123456789abcdef".getBytes()), 15, "ledgercore");

    private static User user() {
        return new User("u@example.com", "hash", "U");
    }

    @Test
    void issuedTokenRoundTripsWithExpectedClaims() throws Exception {
        var key = config.jwtSigningKey(props);
        JwtService service = new JwtService(config.jwtEncoder(key), props, Clock.systemUTC());
        User user = user();

        JwtService.IssuedToken token = service.issue(user);
        Jwt jwt = config.jwtDecoder(key, props).decode(token.value());

        assertThat(token.expiresInSeconds()).isEqualTo(900);
        assertThat(jwt.getSubject()).isEqualTo(user.getId().toString());
        assertThat(jwt.getClaimAsString("role")).isEqualTo("USER");
        assertThat(jwt.getClaimAsString("iss")).isEqualTo("ledgercore");
        assertThat(jwt.getHeaders()).containsEntry("alg", "HS256");
        assertThat(jwt.getExpiresAt()).isEqualTo(jwt.getIssuedAt().plusSeconds(900));
    }

    @Test
    void tokenIssuedLongAgoHasExpired() throws Exception {
        var key = config.jwtSigningKey(props);
        Clock past = Clock.fixed(Instant.now().minusSeconds(3600), ZoneOffset.UTC);
        String token = new JwtService(config.jwtEncoder(key), props, past).issue(user()).value();
        JwtDecoder decoder = config.jwtDecoder(key, props);
        assertThatThrownBy(() -> decoder.decode(token))
                .isInstanceOf(JwtValidationException.class)
                .hasMessageContaining("expired");
    }

    @Test
    void tokenFromAnotherKeyFailsSignatureCheck() throws Exception {
        JwtProperties other = new JwtProperties(
                Base64.getEncoder().encodeToString("ffffffffffffffffffffffffffffffff".getBytes()), 15, "ledgercore");
        String token = new JwtService(config.jwtEncoder(config.jwtSigningKey(other)), other, Clock.systemUTC())
                .issue(user()).value();
        JwtDecoder decoder = config.jwtDecoder(config.jwtSigningKey(props), props);
        assertThatThrownBy(() -> decoder.decode(token)).hasMessageContaining("signature");
    }
}
