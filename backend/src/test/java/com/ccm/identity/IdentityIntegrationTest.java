package com.ccm.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ccm.IntegrationTestSupport;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Full-stack identity tests against a real MySQL 8.4 (Testcontainers):
 * login/refresh/me with the migration-seeded admin, user & role management,
 * RBAC enforcement and error rendering (RFC 7807).
 *
 * <p>The methods build on each other and run in {@link Order}.</p>
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class IdentityIntegrationTest extends IntegrationTestSupport {

    private static final String ADMIN_PASSWORD = "Admin@12345";
    private static final String VIEWER_PASSWORD = "Viewer@12345";

    private static Long viewerId;

    // -- phase 0 acceptance: protected endpoints answer 401 with problem+json ----------

    @Test
    @Order(1)
    void unauthenticatedRequestToProtectedEndpointReturns401Problem() throws Exception {
        ResultActions result = mockMvc.perform(get("/api/v1/users"));

        result.andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.status").value(401));
    }

    // -- login / me / refresh ----------------------------------------------------------

    @Test
    @Order(2)
    void seededAdminCanLogIn() throws Exception {
        MvcResult result = login("admin", ADMIN_PASSWORD)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andReturn();

        JsonNode body = json(result);
        assertThat(body.get("expiresIn").asLong()).isEqualTo(30 * 60L);
    }

    @Test
    @Order(3)
    void loginWithWrongPasswordIs401() throws Exception {
        login("admin", "wrong-password")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }

    @Test
    @Order(4)
    void meReturnsSeededAdminProfileWithRoles() throws Exception {
        String token = tokenFor("admin", ADMIN_PASSWORD);

        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("admin"))
                .andExpect(jsonPath("$.organizationName").value("Headquarters"))
                .andExpect(jsonPath("$.roles[0]").value("ADMIN"));
    }

    @Test
    @Order(5)
    void refreshReturnsWorkingAccessToken() throws Exception {
        JsonNode tokens = tokensOf(login("admin", ADMIN_PASSWORD).andReturn());

        MvcResult result = mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + tokens.get("refreshToken").asText() + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andReturn();

        String newAccess = json(result).get("accessToken").asText();
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + newAccess))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("admin"));
    }

    @Test
    @Order(6)
    void refreshWithAccessTokenInsteadOfRefreshTokenIs401() throws Exception {
        JsonNode tokens = tokensOf(login("admin", ADMIN_PASSWORD).andReturn());

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + tokens.get("accessToken").asText() + "\"}"))
                .andExpect(status().isUnauthorized());
    }

    // -- user management ----------------------------------------------------------------

    @Test
    @Order(10)
    void adminCreatesUser() throws Exception {
        String token = tokenFor("admin", ADMIN_PASSWORD);

        MvcResult result = mockMvc.perform(post("/api/v1/users")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "viewer1",
                                  "password": "%s",
                                  "fullName": "Vera Viewer",
                                  "email": "viewer1@example.com",
                                  "organizationId": 1,
                                  "roleCodes": ["VIEWER"]
                                }
                                """.formatted(VIEWER_PASSWORD)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.username").value("viewer1"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.roles[0]").value("VIEWER"))
                .andExpect(jsonPath("$.organizationName").value("Headquarters"))
                .andReturn();

        viewerId = json(result).get("id").asLong();
    }

    @Test
    @Order(11)
    void duplicateUsernameIs409() throws Exception {
        String token = tokenFor("admin", ADMIN_PASSWORD);

        mockMvc.perform(post("/api/v1/users")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "viewer1",
                                  "password": "%s",
                                  "fullName": "Another One",
                                  "organizationId": 1,
                                  "roleCodes": ["VIEWER"]
                                }
                                """.formatted(VIEWER_PASSWORD)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE"));
    }

    @Test
    @Order(12)
    void invalidCreatePayloadIs400() throws Exception {
        String token = tokenFor("admin", ADMIN_PASSWORD);

        mockMvc.perform(post("/api/v1/users")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "x!",
                                  "password": "short",
                                  "fullName": "",
                                  "organizationId": 1,
                                  "roleCodes": ["VIEWER"]
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors").isNotEmpty());
    }

    @Test
    @Order(13)
    void unknownRoleIs404() throws Exception {
        String token = tokenFor("admin", ADMIN_PASSWORD);

        mockMvc.perform(post("/api/v1/users")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "viewer2",
                                  "password": "%s",
                                  "fullName": "Second Viewer",
                                  "organizationId": 1,
                                  "roleCodes": ["NOT_A_ROLE"]
                                }
                                """.formatted(VIEWER_PASSWORD)))
                .andExpect(status().isNotFound());
    }

    @Test
    @Order(14)
    void nonAdminCannotCreateUsers() throws Exception {
        String viewerToken = tokenFor("viewer1", VIEWER_PASSWORD);

        mockMvc.perform(post("/api/v1/users")
                        .header("Authorization", "Bearer " + viewerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "hacker",
                                  "password": "%s",
                                  "fullName": "Hacker",
                                  "organizationId": 1,
                                  "roleCodes": ["ADMIN"]
                                }
                                """.formatted(VIEWER_PASSWORD)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    @Order(15)
    void adminCanSearchAndFetchUsers() throws Exception {
        String token = tokenFor("admin", ADMIN_PASSWORD);

        mockMvc.perform(get("/api/v1/users").param("keyword", "viewer1")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].username").value("viewer1"));

        mockMvc.perform(get("/api/v1/users/" + viewerId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("viewer1"));
    }

    // -- status lifecycle ------------------------------------------------------------------

    @Test
    @Order(20)
    void adminCannotDeactivateSelf() throws Exception {
        String token = tokenFor("admin", ADMIN_PASSWORD);

        mockMvc.perform(put("/api/v1/users/1/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"INACTIVE\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATE"));
    }

    @Test
    @Order(21)
    void deactivatedUserCannotLogIn() throws Exception {
        String token = tokenFor("admin", ADMIN_PASSWORD);

        mockMvc.perform(put("/api/v1/users/" + viewerId + "/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"INACTIVE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INACTIVE"));

        login("viewer1", VIEWER_PASSWORD).andExpect(status().isUnauthorized());

        mockMvc.perform(put("/api/v1/users/" + viewerId + "/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ACTIVE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        login("viewer1", VIEWER_PASSWORD).andExpect(status().isOk());
    }

    // -- roles & organizations ---------------------------------------------------------------

    @Test
    @Order(30)
    void rolesAreListedForAuthenticatedUsersAndSeeded() throws Exception {
        String token = tokenFor("admin", ADMIN_PASSWORD);

        mockMvc.perform(get("/api/v1/roles").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(5));
    }

    @Test
    @Order(31)
    void adminCanCreateOrganizationButDuplicatesAreRejected() throws Exception {
        String token = tokenFor("admin", ADMIN_PASSWORD);

        mockMvc.perform(post("/api/v1/organizations")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"BRANCH1\",\"name\":\"Branch One\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("BRANCH1"));

        mockMvc.perform(post("/api/v1/organizations")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"BRANCH1\",\"name\":\"Branch One Again\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE"));
    }
}
