package com.ccm.project;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ccm.IntegrationTestSupport;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Full-stack project tests against a real MySQL 8.4: project CRUD, row-level visibility
 * (Phase 2 acceptance: project managers can only see/edit their projects), membership
 * rules, optimistic locking, status lifecycle and the user directory.
 *
 * <p>Each test creates its own project with a distinctive code; the methods are independent.</p>
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ProjectIntegrationTest extends IntegrationTestSupport {

    private static final String PASSWORD = "Secret@12345";
    private static final long HQ = 1L;

    private String adminToken;
    private String aliceToken;
    private String bobToken;
    private String carolToken;
    private String daveToken;
    private String frankToken;
    private String otherAdminToken;

    private Long aliceId;
    private Long bobId;
    private Long carolId;
    private Long daveId;
    private Long erinId;
    private Long frankId;

    // Fixtures: alice / bob are contract managers, carol / dave / erin are viewers (erin is
    // deactivated), frank and other_admin belong to a second organization.
    @BeforeAll
    void seedUsers() throws Exception {
        adminToken = tokenFor("admin", "Admin@12345");
        JsonNode branch = create("/api/v1/organizations", adminToken, Map.of("code", "BRANCH2", "name", "Branch Two"));
        long branchId = branch.get("id").asLong();

        aliceId = createUser("pm_alice", "Alice Anderson", "CONTRACT_MANAGER", HQ);
        bobId = createUser("pm_bob", "Bob Brown", "CONTRACT_MANAGER", HQ);
        carolId = createUser("eng_carol", "Carol Clark", "VIEWER", HQ);
        daveId = createUser("eng_dave", "Dave Dixon", "VIEWER", HQ);
        erinId = createUser("eng_erin", "Erin Evans", "VIEWER", HQ);
        frankId = createUser("other_frank", "Frank Foster", "VIEWER", branchId);
        createUser("other_admin", "Olive Other", "ADMIN", branchId);

        httpPut("/api/v1/users/" + erinId + "/status", adminToken, Map.of("status", "INACTIVE"))
                .andExpect(status().isOk());

        aliceToken = tokenFor("pm_alice", PASSWORD);
        bobToken = tokenFor("pm_bob", PASSWORD);
        carolToken = tokenFor("eng_carol", PASSWORD);
        daveToken = tokenFor("eng_dave", PASSWORD);
        frankToken = tokenFor("other_frank", PASSWORD);
        otherAdminToken = tokenFor("other_admin", PASSWORD);
    }

    // -- creation ---------------------------------------------------------------------------

    @Test
    void contractManagerCreatesProjectAndBecomesItsManager() throws Exception {
        JsonNode body = create("/api/v1/projects", aliceToken, projectPayload("PRJ-CREATE", "Harbour Tower"));

        assertThat(body.get("status").asText()).isEqualTo("ACTIVE");
        assertThat(body.get("myRole").asText()).isEqualTo("MANAGER");
        assertThat(body.get("canEdit").asBoolean()).isTrue();
        assertThat(body.get("organizationId").asLong()).isEqualTo(HQ);
        assertThat(body.get("version").asLong()).isZero();
        assertThat(body.get("budgetAmount").decimalValue()).isEqualByComparingTo("1250000.50");
        assertThat(body.get("budgetCurrency").asText()).isEqualTo("CNY");
        assertThat(body.hasNonNull("createdAt")).isTrue();

        // the creator is persisted as the only member
        JsonNode members = json(httpGet("/api/v1/projects/" + id(body) + "/members", aliceToken)
                .andExpect(status().isOk()).andReturn());
        assertThat(members.size()).isEqualTo(1);
        assertThat(members.get(0).get("userId").asLong()).isEqualTo(aliceId);
        assertThat(members.get(0).get("projectRole").asText()).isEqualTo("MANAGER");
        assertThat(members.get(0).get("username").asText()).isEqualTo("pm_alice");
    }

    @Test
    void usersWithoutTheContractManagerRoleCannotCreateProjects() throws Exception {
        httpPost("/api/v1/projects", carolToken, projectPayload("PRJ-FORBIDDEN", "Nope"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void duplicateCodeIsRejectedWithinTheOrganization() throws Exception {
        create("/api/v1/projects", aliceToken, projectPayload("PRJ-DUP", "First"));

        httpPost("/api/v1/projects", bobToken, projectPayload("PRJ-DUP", "Second"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE"));
    }

    @Test
    void invalidCreatePayloadsAreRejected() throws Exception {
        // planned end before start
        Map<String, Object> badDates = projectPayload("PRJ-BAD-1", "Dates");
        badDates.put("startDate", "2026-03-10");
        badDates.put("plannedEndDate", "2026-03-01");
        httpPost("/api/v1/projects", aliceToken, badDates)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        // budget without currency
        Map<String, Object> noCurrency = projectPayload("PRJ-BAD-2", "Currency");
        noCurrency.put("budgetAmount", "100.00");
        noCurrency.put("budgetCurrency", "");
        httpPost("/api/v1/projects", aliceToken, noCurrency).andExpect(status().isBadRequest());

        // malformed currency code
        Map<String, Object> badCurrency = projectPayload("PRJ-BAD-3", "Currency");
        badCurrency.put("budgetAmount", "100.00");
        badCurrency.put("budgetCurrency", "EU");
        httpPost("/api/v1/projects", aliceToken, badCurrency).andExpect(status().isBadRequest());

        // negative budget
        Map<String, Object> negative = projectPayload("PRJ-BAD-4", "Budget");
        negative.put("budgetAmount", "-0.01");
        httpPost("/api/v1/projects", aliceToken, negative)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.budgetAmount").exists());

        // missing name
        Map<String, Object> noName = projectPayload("PRJ-BAD-5", "x");
        noName.put("name", "");
        httpPost("/api/v1/projects", aliceToken, noName).andExpect(status().isBadRequest());

        // nothing above was persisted
        httpGet("/api/v1/projects?keyword=PRJ-BAD", adminToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    // -- visibility (Phase 2 acceptance) ------------------------------------------------------

    @Test
    void projectsAreInvisibleToNonMembers() throws Exception {
        Long projectId = createProjectId(aliceToken, "PRJ-VIS", "Secret Works");

        for (String token : List.of(bobToken, carolToken, frankToken, otherAdminToken)) {
            httpGet("/api/v1/projects/" + projectId, token)
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("NOT_FOUND"));
            httpGet("/api/v1/projects/" + projectId + "/members", token).andExpect(status().isNotFound());
        }
        assertThat(ids(httpGet("/api/v1/projects", bobToken))).doesNotContain(projectId);
        assertThat(ids(httpGet("/api/v1/projects", carolToken))).doesNotContain(projectId);

        // the manager sees it in the list, the organization's administrator sees the project itself
        assertThat(ids(httpGet("/api/v1/projects", aliceToken))).contains(projectId);
        JsonNode forAdmin = json(httpGet("/api/v1/projects/" + projectId, adminToken)
                .andExpect(status().isOk()).andReturn());
        assertThat(forAdmin.get("myRole").isNull()).isTrue();
        assertThat(forAdmin.get("canEdit").asBoolean()).isTrue();
        assertThat(ids(httpGet("/api/v1/projects?keyword=PRJ-VIS", adminToken))).contains(projectId);
    }

    @Test
    void membersCanReadButOnlyManagersCanWrite() throws Exception {
        Long projectId = createProjectId(aliceToken, "PRJ-MEM", "Shared Works");

        JsonNode member = create("/api/v1/projects/" + projectId + "/members", aliceToken,
                Map.of("userId", carolId, "projectRole", "ENGINEER"));
        assertThat(member.get("username").asText()).isEqualTo("eng_carol");
        assertThat(member.get("fullName").asText()).isEqualTo("Carol Clark");
        assertThat(member.get("userStatus").asText()).isEqualTo("ACTIVE");
        assertThat(member.hasNonNull("joinedAt")).isTrue();

        JsonNode forCarol = json(httpGet("/api/v1/projects/" + projectId, carolToken)
                .andExpect(status().isOk()).andReturn());
        assertThat(forCarol.get("myRole").asText()).isEqualTo("ENGINEER");
        assertThat(forCarol.get("canEdit").asBoolean()).isFalse();
        assertThat(ids(httpGet("/api/v1/projects", carolToken))).contains(projectId);

        httpPut("/api/v1/projects/" + projectId, carolToken, updatePayload("PRJ-MEM", "Taken over", 0))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        httpPost("/api/v1/projects/" + projectId + "/members", carolToken,
                Map.of("userId", daveId, "projectRole", "VIEWER"))
                .andExpect(status().isForbidden());
        httpPut("/api/v1/projects/" + projectId + "/status", carolToken, Map.of("status", "COMPLETED"))
                .andExpect(status().isForbidden());
        httpDelete("/api/v1/projects/" + projectId, carolToken).andExpect(status().isForbidden());

        // administrators of the same organization may manage members without being members
        httpPost("/api/v1/projects/" + projectId + "/members", adminToken,
                Map.of("userId", daveId, "projectRole", "VIEWER"))
                .andExpect(status().isCreated());
        httpGet("/api/v1/projects/" + projectId, daveToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.myRole").value("VIEWER"));
    }

    // -- membership rules -----------------------------------------------------------------------

    @Test
    void addingMembersIsValidated() throws Exception {
        Long projectId = createProjectId(aliceToken, "PRJ-ADD", "Validated");

        httpPost("/api/v1/projects/" + projectId + "/members", aliceToken,
                Map.of("userId", 999_999L, "projectRole", "VIEWER"))
                .andExpect(status().isNotFound());
        // user of another organization: indistinguishable from "unknown"
        httpPost("/api/v1/projects/" + projectId + "/members", aliceToken,
                Map.of("userId", frankId, "projectRole", "VIEWER"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        // deactivated user
        httpPost("/api/v1/projects/" + projectId + "/members", aliceToken,
                Map.of("userId", erinId, "projectRole", "VIEWER"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATE"));
        // already a member
        httpPost("/api/v1/projects/" + projectId + "/members", aliceToken,
                Map.of("userId", aliceId, "projectRole", "VIEWER"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE"));
        // unknown project role
        httpPost("/api/v1/projects/" + projectId + "/members", aliceToken,
                Map.of("userId", carolId, "projectRole", "SUPERUSER"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void aProjectAlwaysKeepsOneManager() throws Exception {
        Long projectId = createProjectId(aliceToken, "PRJ-LAST", "Managed");
        String basePath = "/api/v1/projects/" + projectId;
        String membersPath = basePath + "/members/";

        httpDelete(membersPath + aliceId, aliceToken)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATE"));
        httpPut(membersPath + aliceId, aliceToken, Map.of("projectRole", "ENGINEER"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATE"));

        httpPost(basePath + "/members", aliceToken, Map.of("userId", bobId, "projectRole", "MANAGER"))
                .andExpect(status().isCreated());

        httpPut(membersPath + aliceId, aliceToken, Map.of("projectRole", "ENGINEER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.projectRole").value("ENGINEER"));

        // alice is no longer a manager and may not remove the remaining manager
        httpDelete(membersPath + bobId, aliceToken).andExpect(status().isForbidden());

        httpDelete(membersPath + aliceId, bobToken).andExpect(status().isNoContent());
        JsonNode members = json(httpGet(basePath + "/members", bobToken).andReturn());
        assertThat(members.size()).isEqualTo(1);
        assertThat(members.get(0).get("userId").asLong()).isEqualTo(bobId);
        assertThat(members.get(0).get("projectRole").asText()).isEqualTo("MANAGER");
    }

    // -- update / optimistic locking --------------------------------------------------------------

    @Test
    void updatesRequireTheVersionThatWasLoaded() throws Exception {
        Long projectId = createProjectId(aliceToken, "PRJ-VER", "Versioned");
        String path = "/api/v1/projects/" + projectId;

        JsonNode first = json(httpPut(path, aliceToken, updatePayload("PRJ-VER", "Version 1", 0))
                .andExpect(status().isOk()).andReturn());
        assertThat(first.get("name").asText()).isEqualTo("Version 1");
        assertThat(first.get("version").asLong()).isEqualTo(1L);

        httpPut(path, aliceToken, updatePayload("PRJ-VER", "Stale write", 0))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("VERSION_CONFLICT"));

        httpPut(path, aliceToken, updatePayload("PRJ-VER", "Version 2", 1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(2));

        // version is mandatory
        Map<String, Object> withoutVersion = updatePayload("PRJ-VER", "No version", 0);
        withoutVersion.remove("version");
        httpPut(path, aliceToken, withoutVersion)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    // -- status lifecycle -----------------------------------------------------------------------------

    @Test
    void statusLifecycleIsEnforced() throws Exception {
        Long projectId = createProjectId(aliceToken, "PRJ-LIFE", "Lifecycle");
        String path = "/api/v1/projects/" + projectId;

        JsonNode completed = json(httpPut(path + "/status", aliceToken, Map.of("status", "COMPLETED"))
                .andExpect(status().isOk()).andReturn());
        assertThat(completed.get("status").asText()).isEqualTo("COMPLETED");

        // completed projects are read-only
        httpPost(path + "/members", aliceToken, Map.of("userId", carolId, "projectRole", "VIEWER"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATE"));
        httpPut(path, aliceToken, updatePayload("PRJ-LIFE", "Late edit", completed.get("version").asLong()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATE"));

        // reopening is possible, cancelling through the status endpoint is not
        httpPut(path + "/status", aliceToken, Map.of("status", "ACTIVE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));
        httpPut(path + "/status", aliceToken, Map.of("status", "CANCELLED"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        // DELETE = cancel, and cancelled is final
        httpDelete(path, aliceToken).andExpect(status().isNoContent());
        JsonNode cancelled = json(httpGet(path, aliceToken).andExpect(status().isOk()).andReturn());
        assertThat(cancelled.get("status").asText()).isEqualTo("CANCELLED");
        httpPut(path + "/status", aliceToken, Map.of("status", "ACTIVE"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATE"));
        httpDelete(path, aliceToken)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATE"));
    }

    // -- listing -----------------------------------------------------------------------------------------

    @Test
    void administratorsCanFilterByKeywordAndStatus() throws Exception {
        // keyword matches the name…
        Long alpha = createProjectId(adminToken, "PRJ-ADM-A", "Alpha Tower");
        Long beta = createProjectId(adminToken, "PRJ-ADM-B", "Beta Bridge");
        httpPut("/api/v1/projects/" + beta + "/status", adminToken, Map.of("status", "COMPLETED"))
                .andExpect(status().isOk());

        assertThat(ids(httpGet("/api/v1/projects?keyword=Alpha", adminToken))).containsExactly(alpha);
        // …and also the code, combined with a status filter
        assertThat(ids(httpGet("/api/v1/projects?keyword=PRJ-ADM&status=COMPLETED", adminToken)))
                .containsExactly(beta);
        httpGet("/api/v1/projects?status=BOGUS", adminToken).andExpect(status().isBadRequest());
    }

    @Test
    void directoryListsActiveUsersOfTheCallersOrganizationOnly() throws Exception {
        ResultActions result = httpGet("/api/v1/users/directory?keyword=eng_", carolToken).andExpect(status().isOk());
        JsonNode page = json(result.andReturn());
        List<String> usernames = StreamSupport.stream(page.get("content").spliterator(), false)
                .map(n -> n.get("username").asText()).toList();
        assertThat(usernames).contains("eng_carol", "eng_dave").doesNotContain("eng_erin", "other_frank");
        // minimal fields only: no contact details, no roles
        JsonNode entry = page.get("content").get(0);
        assertThat(fieldNames(entry)).containsExactlyInAnyOrder("id", "username", "fullName");

        // the ADMIN-only user list stays closed to ordinary users
        httpGet("/api/v1/users", carolToken).andExpect(status().isForbidden());

        // another organization sees only its own people (directory order is not guaranteed)
        assertThat(directoryUsernames(frankToken, "eng_")).isEmpty();
        assertThat(directoryUsernames(frankToken, "other_"))
                .containsExactlyInAnyOrder("other_admin", "other_frank");
    }

    // -- helpers ------------------------------------------------------------------------------------------

    private Long createUser(String username, String fullName, String role, long organizationId) throws Exception {
        JsonNode body = create("/api/v1/users", adminToken, Map.of(
                "username", username,
                "password", PASSWORD,
                "fullName", fullName,
                "organizationId", organizationId,
                "roleCodes", List.of(role)));
        return body.get("id").asLong();
    }

    private Long createProjectId(String token, String code, String name) throws Exception {
        return id(create("/api/v1/projects", token, projectPayload(code, name)));
    }

    private static Map<String, Object> projectPayload(String code, String name) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("code", code);
        payload.put("name", name);
        payload.put("owner", "ACME Development");
        payload.put("location", "Shanghai");
        payload.put("startDate", "2026-01-15");
        payload.put("plannedEndDate", "2027-06-30");
        payload.put("budgetAmount", new BigDecimal("1250000.50"));
        payload.put("budgetCurrency", "CNY");
        payload.put("description", "Integration test project");
        return payload;
    }

    private static Map<String, Object> updatePayload(String code, String name, long version) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("version", version);
        payload.put("code", code);
        payload.put("name", name);
        return payload;
    }

    /** POST and assert 201 CREATED; returns the created body. */
    private JsonNode create(String path, String token, Object body) throws Exception {
        return json(httpPost(path, token, body).andExpect(status().isCreated()).andReturn());
    }

    private static Long id(JsonNode body) {
        return body.get("id").asLong();
    }

    private List<Long> ids(ResultActions result) throws Exception {
        return ids(json(result.andReturn()));
    }

    private static List<Long> ids(JsonNode page) {
        return StreamSupport.stream(page.get("content").spliterator(), false)
                .map(node -> node.get("id").asLong()).toList();
    }

    private List<String> directoryUsernames(String token, String keyword) throws Exception {
        JsonNode page = json(httpGet("/api/v1/users/directory?keyword=" + keyword, token)
                .andExpect(status().isOk()).andReturn());
        return StreamSupport.stream(page.get("content").spliterator(), false)
                .map(node -> node.get("username").asText()).toList();
    }

    private static List<String> fieldNames(JsonNode node) {
        return StreamSupport.stream(((Iterable<String>) node::fieldNames).spliterator(), false).toList();
    }
}
