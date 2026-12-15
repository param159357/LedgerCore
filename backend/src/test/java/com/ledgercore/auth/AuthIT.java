package com.ledgercore.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;
import com.ledgercore.support.TestData;
import com.ledgercore.support.TestData.TestUser;
import com.ledgercore.support.TokenForge;
import com.ledgercore.support.WebIntegrationTestBase;

/** Module 1 end-to-end: register, login, /me, and every way a token can be rejected. */
class AuthIT extends WebIntegrationTestBase {

    @Autowired
    private JwtDecoder jwtDecoder;

    private ResultActions register(String email, String password, String fullName) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(TestData.registerJson(email, password, fullName)));
    }

    private ResultActions login(String email, String password) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(TestData.loginJson(email, password)));
    }

    @Test
    void registerCreatesUserWithBcryptHashAndNormalisedEmail() throws Exception {
        String email = TestData.uniqueEmail("Reg").toUpperCase();
        register(email, TestData.PASSWORD, "  Asha Rao ")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value(email.toLowerCase()))
                .andExpect(jsonPath("$.fullName").value("Asha Rao"))
                .andExpect(jsonPath("$.role").value("USER"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.password").doesNotExist());

        Map<String, Object> row = new JdbcTemplate(superuserDataSource()).queryForMap(
                "SELECT password_hash, role, enabled FROM users WHERE email = ?", email.toLowerCase());
        String hash = (String) row.get("password_hash");
        assertThat(hash).startsWith("$2").doesNotContain(TestData.PASSWORD);
        assertThat(row.get("role")).isEqualTo("USER");
        assertThat(row.get("enabled")).isEqualTo(true);
    }

    @Test
    void duplicateEmailInAnyCaseReturns409() throws Exception {
        String email = TestData.uniqueEmail("dup");
        register(email, TestData.PASSWORD, "First").andExpect(status().isCreated());
        register(email.toUpperCase(), TestData.PASSWORD, "Second")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(AuthService.EMAIL_ALREADY_REGISTERED));
    }

    @Test
    void weakOrInvalidInputReturns400WithFieldErrors() throws Exception {
        register(TestData.uniqueEmail("weak"), "short", "Name")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[*].field", hasItem("password")));
        register("not-an-email", TestData.PASSWORD, "Name")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field", hasItem("email")));
        register(TestData.uniqueEmail("blank"), TestData.PASSWORD, " ")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field", hasItem("fullName")));
        // 40 two-byte characters = 80 bytes: over BCrypt's 72-byte limit although under 72 chars.
        register(TestData.uniqueEmail("long"), "é".repeat(40), "Name")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field", hasItem("passwordWithinBcryptLimit")));
    }

    @Test
    void loginReturnsValidBearerTokenWithSubjectAndRole() throws Exception {
        String email = TestData.uniqueEmail("login");
        String id = JsonPath.read(register(email, TestData.PASSWORD, "Login User")
                .andReturn().getResponse().getContentAsString(), "$.id");

        String body = login(email.toUpperCase(), TestData.PASSWORD)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(15 * 60))
                .andReturn().getResponse().getContentAsString();

        Jwt jwt = jwtDecoder.decode(JsonPath.read(body, "$.accessToken"));
        assertThat(jwt.getSubject()).isEqualTo(id);
        assertThat(jwt.getClaimAsString("role")).isEqualTo("USER");
        assertThat(jwt.getClaimAsString("iss")).isEqualTo("ledgercore");
        assertThat(jwt.getExpiresAt()).isEqualTo(jwt.getIssuedAt().plusSeconds(15 * 60));
    }

    @Test
    void wrongPasswordAndUnknownEmailGiveTheSameResponse() throws Exception {
        TestUser user = data.createUser();
        MvcResult wrongPassword = login(user.email(), "wrong-password-123").andReturn();
        MvcResult unknownEmail = login(TestData.uniqueEmail("ghost"), TestData.PASSWORD).andReturn();

        assertThat(wrongPassword.getResponse().getStatus()).isEqualTo(401);
        assertThat(unknownEmail.getResponse().getStatus()).isEqualTo(401);
        assertThat(withoutTraceId(wrongPassword)).isEqualTo(withoutTraceId(unknownEmail));
        assertThat(wrongPassword.getResponse().getContentAsString())
                .contains(InvalidCredentialsException.CODE);
    }

    @Test
    void disabledUserCannotLogIn() throws Exception {
        TestUser user = data.createUser();
        new JdbcTemplate(appDataSource()).update("UPDATE users SET enabled = false WHERE id = ?", user.id());
        login(user.email(), TestData.PASSWORD)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(InvalidCredentialsException.CODE));
    }

    @Test
    void meReturnsTheUserFromTheToken() throws Exception {
        TestUser user = data.createUser();
        mockMvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, user.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(user.id().toString()))
                .andExpect(jsonPath("$.email").value(user.email()))
                .andExpect(jsonPath("$.role").value("USER"));
    }

    @Test
    void protectedEndpointWithoutTokenReturns401ProblemDetail() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, containsString("Bearer")))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.traceId").exists());
    }

    @Test
    void expiredTokenIsRejected() throws Exception {
        TestUser user = data.createUser();
        Instant past = Instant.now().minusSeconds(3600);
        String expired = TokenForge.sign(JWT_SECRET, "ledgercore", user.id(), "USER", past, past.plusSeconds(600));
        assertRejected(expired);
    }

    @Test
    void tamperedTokenIsRejected() throws Exception {
        TestUser user = data.createUser();
        String[] parts = user.token().split("\\.");
        // Swap the payload for one claiming ADMIN, keeping the original signature.
        String forgedPayload = Base64.getUrlEncoder().withoutPadding().encodeToString(
                new String(Base64.getUrlDecoder().decode(parts[1])).replace("\"USER\"", "\"ADMIN\"").getBytes());
        assertRejected(parts[0] + "." + forgedPayload + "." + parts[2]);
    }

    @Test
    void tokenSignedWithAnotherKeyIsRejected() throws Exception {
        TestUser user = data.createUser();
        byte[] otherKey = new byte[32];
        new java.security.SecureRandom().nextBytes(otherKey);
        Instant now = Instant.now();
        assertRejected(TokenForge.sign(Base64.getEncoder().encodeToString(otherKey), "ledgercore",
                user.id(), "USER", now, now.plusSeconds(600)));
    }

    @Test
    void tokenFromAnotherIssuerOrWithoutRoleIsRejected() throws Exception {
        TestUser user = data.createUser();
        Instant now = Instant.now();
        assertRejected(TokenForge.sign(JWT_SECRET, "evil-issuer", user.id(), "USER", now, now.plusSeconds(600)));
        assertRejected(TokenForge.sign(JWT_SECRET, "ledgercore", user.id(), null, now, now.plusSeconds(600)));
    }

    @Test
    void unsignedAlgNoneTokenIsRejected() throws Exception {
        TestUser user = data.createUser();
        String header = Base64.getUrlEncoder().withoutPadding().encodeToString("{\"alg\":\"none\"}".getBytes());
        String payload = user.token().split("\\.")[1];
        assertRejected(header + "." + payload + ".");
    }

    @Test
    void garbageTokenIsRejected() throws Exception {
        assertRejected("not-a-jwt");
        assertRejected(UUID.randomUUID().toString());
    }

    private void assertRejected(String token) throws Exception {
        mockMvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    private static String withoutTraceId(MvcResult result) throws Exception {
        return result.getResponse().getContentAsString().replaceAll("\"traceId\":\"[^\"]*\"", "");
    }
}
