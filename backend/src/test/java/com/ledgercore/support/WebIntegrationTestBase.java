package com.ledgercore.support;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

/** Full Spring context + real PostgreSQL + MockMvc through the real security filter chain. */
@AutoConfigureMockMvc
public abstract class WebIntegrationTestBase extends IntegrationTestBase {

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected PasswordEncoder passwordEncoder;

    protected TestData data;

    @BeforeEach
    void initTestData() {
        data = new TestData(mockMvc, passwordEncoder, ownerDataSource());
    }
}
