package com.ledgercore.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import javax.sql.DataSource;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;

/**
 * Creates test users and accounts through the real API. Every call uses a unique email, because
 * tests share one database and never delete data. ADMINs can't be created through the API or the
 * app role, so {@link #createAdmin()} inserts them with OWNER credentials, like the bootstrap does.
 */
public class TestData {

    public static final String PASSWORD = "correct-horse-battery";

    private final MockMvc mockMvc;
    private final PasswordEncoder passwordEncoder;
    private final DataSource ownerDataSource;

    public TestData(MockMvc mockMvc, PasswordEncoder passwordEncoder, DataSource ownerDataSource) {
        this.mockMvc = mockMvc;
        this.passwordEncoder = passwordEncoder;
        this.ownerDataSource = ownerDataSource;
    }

    public record TestUser(UUID id, String email, String token) {
        public String bearer() {
            return "Bearer " + token;
        }
    }

    public static String uniqueEmail(String prefix) {
        return prefix + "-" + UUID.randomUUID() + "@example.com";
    }

    public static String registerJson(String email, String password, String fullName) {
        return """
                {"email":"%s","password":"%s","fullName":"%s"}""".formatted(email, password, fullName);
    }

    public static String loginJson(String email, String password) {
        return """
                {"email":"%s","password":"%s"}""".formatted(email, password);
    }

    /** Registers a USER through the API and logs in. */
    public TestUser createUser() throws Exception {
        String email = uniqueEmail("user");
        String body = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerJson(email, PASSWORD, "Test User")))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        UUID id = UUID.fromString(JsonPath.read(body, "$.id"));
        return new TestUser(id, email, login(email, PASSWORD));
    }

    /** Inserts an ADMIN with owner credentials (the app role can't) and logs in through the API. */
    public TestUser createAdmin() throws Exception {
        String email = uniqueEmail("admin");
        UUID id = UUID.randomUUID();
        new JdbcTemplate(ownerDataSource).update(
                "INSERT INTO users (id, email, password_hash, full_name, role) VALUES (?, ?, ?, ?, 'ADMIN')",
                id, email, passwordEncoder.encode(PASSWORD), "Test Admin");
        return new TestUser(id, email, login(email, PASSWORD));
    }

    public String login(String email, String password) throws Exception {
        String body = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson(email, password)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.accessToken");
    }

    /** Funds an account through the real admin deposit endpoint. */
    public void deposit(TestUser admin, UUID account, long amountPaise) throws Exception {
        mockMvc.perform(post("/api/v1/admin/deposits")
                        .header(HttpHeaders.AUTHORIZATION, admin.bearer())
                        .header("Idempotency-Key", "fund-" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accountId\":\"" + account + "\",\"amountPaise\":" + amountPaise + "}"))
                .andExpect(status().isCreated());
    }

    /** Opens an account for the user through the API and returns its id. */
    public UUID createAccount(TestUser user) throws Exception {
        String body = mockMvc.perform(post("/api/v1/accounts").header(HttpHeaders.AUTHORIZATION, user.bearer()))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(body, "$.id"));
    }
}
