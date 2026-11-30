package com.ccm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.utility.DockerImageName;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * Base class for full-stack tests against a real MySQL 8.4.
 *
 * <p>A single container is started per test JVM and shared by every subclass, so all
 * integration classes also share one Spring context and one database. Tests must
 * therefore use their own, distinctive data (user names, codes…) instead of assuming a
 * pristine database.</p>
 *
 * <p>Subclasses that create fixtures in {@code @BeforeAll} should use
 * {@code @TestInstance(TestInstance.Lifecycle.PER_CLASS)} so that this instance's
 * autowired fields are available there.</p>
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class IntegrationTestSupport {

    /** Started once per JVM (not per class); reaped by Ryuk when the JVM exits. */
    @ServiceConnection
    static final MySQLContainer<?> MYSQL = startMySql();

    private static MySQLContainer<?> startMySql() {
        MySQLContainer<?> container = new MySQLContainer<>(DockerImageName.parse("mysql:8.4"));
        container.start();
        return container;
    }

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected ObjectMapper objectMapper;

    // -- requests ---------------------------------------------------------------------------

    protected ResultActions login(String username, String password) throws Exception {
        return httpPost("/api/v1/auth/login", null, java.util.Map.of("username", username, "password", password));
    }

    // Named http* on purpose: names like get/post would shadow MockMvcRequestBuilders in subclasses.

    protected ResultActions httpGet(String path, String token) throws Exception {
        return perform(get(path), token, null);
    }

    protected ResultActions httpPost(String path, String token, Object body) throws Exception {
        return perform(post(path), token, body);
    }

    protected ResultActions httpPut(String path, String token, Object body) throws Exception {
        return perform(put(path), token, body);
    }

    protected ResultActions httpDelete(String path, String token) throws Exception {
        return perform(delete(path), token, null);
    }

    protected ResultActions perform(MockHttpServletRequestBuilder request, String token, Object body)
            throws Exception {
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(body));
        }
        return mockMvc.perform(request);
    }

    // -- responses --------------------------------------------------------------------------

    protected JsonNode json(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    protected JsonNode tokensOf(MvcResult result) throws Exception {
        return json(result);
    }

    protected String accessTokenOf(MvcResult result) throws Exception {
        return tokensOf(result).get("accessToken").asText();
    }

    /** Logs in and returns the access token; fails the test when the login is rejected. */
    protected String tokenFor(String username, String password) throws Exception {
        MvcResult result = login(username, password).andReturn();
        if (result.getResponse().getStatus() != 200) {
            throw new IllegalStateException("Login of '%s' failed: %d %s".formatted(username,
                    result.getResponse().getStatus(), result.getResponse().getContentAsString()));
        }
        return accessTokenOf(result);
    }
}
