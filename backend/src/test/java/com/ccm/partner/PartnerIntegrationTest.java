package com.ccm.partner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ccm.IntegrationTestSupport;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Full-stack partner tests against a real MySQL 8.4: registration, directory reads for
 * all users of the organization, organization isolation, optimistic locking, contact
 * management with the single-primary rule and the status lifecycle.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PartnerIntegrationTest extends IntegrationTestSupport {

    private static final String PASSWORD = "Secret@12345";
    private static final long HQ = 1L;

    private String adminToken;
    private String managerToken;
    private String viewerToken;
    private String foreignToken;
    private String foreignAdminToken;

    private Long managerId;

    @BeforeAll
    void seedUsers() throws Exception {
        adminToken = tokenFor("admin", "Admin@12345");
        JsonNode branch = create("/api/v1/organizations", adminToken, Map.of("code", "BRANCH3", "name", "Branch Three"));
        long branchId = branch.get("id").asLong();

        managerId = createUser("p3_manager", "Paula Manager", "CONTRACT_MANAGER", HQ);
        createUser("p3_viewer", "Vince Viewer", "VIEWER", HQ);
        createUser("p3_foreign", "Fiona Foreign", "VIEWER", branchId);
        createUser("p3_foreign_admin", "Adam Foreign", "ADMIN", branchId);

        managerToken = tokenFor("p3_manager", PASSWORD);
        viewerToken = tokenFor("p3_viewer", PASSWORD);
        foreignToken = tokenFor("p3_foreign", PASSWORD);
        foreignAdminToken = tokenFor("p3_foreign_admin", PASSWORD);
    }

    // -- registration ------------------------------------------------------------------------

    @Test
    void contractManagerRegistersPartnerInOwnOrganization() throws Exception {
        JsonNode body = create("/api/v1/partners", managerToken, partnerPayload("PT3-A", "Acme Steel"));

        assertThat(body.get("status").asText()).isEqualTo("ACTIVE");
        assertThat(body.get("contractable").asBoolean()).isTrue();
        assertThat(body.get("canEdit").asBoolean()).isTrue();
        assertThat(body.get("organizationId").asLong()).isEqualTo(HQ);
        assertThat(body.get("version").asLong()).isZero();
    }

    @Test
    void usersWithoutTheManagerRoleCannotRegisterPartners() throws Exception {
        httpPost("/api/v1/partners", viewerToken, partnerPayload("PT3-FORBIDDEN", "Nope"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void duplicateCodeIsRejectedWithinTheOrganizationButAllowedInAnother() throws Exception {
        create("/api/v1/partners", managerToken, partnerPayload("PT3-DUP", "First"));

        httpPost("/api/v1/partners", adminToken, partnerPayload("PT3-DUP", "Second"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE"));

        // a different organization may use the same code
        create("/api/v1/partners", foreignAdminToken, partnerPayload("PT3-DUP", "Third"));
    }

    @Test
    void invalidPayloadsAreRejected() throws Exception {
        httpPost("/api/v1/partners", managerToken, partnerPayload("PT3-BAD-1", ""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        Map<String, Object> badType = partnerPayload("PT3-BAD-2", "Bad type");
        badType.put("type", "FRIEND");
        httpPost("/api/v1/partners", managerToken, badType).andExpect(status().isBadRequest());

        Map<String, Object> badCode = partnerPayload("PT3 BAD!", "Bad code");
        httpPost("/api/v1/partners", managerToken, badCode).andExpect(status().isBadRequest());

        // contact e-mail format
        Long partnerId = createPartnerId(managerToken, "PT3-BAD-4", "Contact host");
        httpPost("/api/v1/partners/" + partnerId + "/contacts", managerToken,
                Map.of("name", "Wang", "email", "not-an-email"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    // -- reads and organization isolation --------------------------------------------------------

    @Test
    void everyoneInTheOrganizationCanReadButOnlyManagersCanEdit() throws Exception {
        Long partnerId = createPartnerId(managerToken, "PT3-READ", "Readable Steel");

        JsonNode forViewer = json(httpGet("/api/v1/partners/" + partnerId, viewerToken)
                .andExpect(status().isOk()).andReturn());
        assertThat(forViewer.get("canEdit").asBoolean()).isFalse();
        assertThat(forViewer.get("contractable").asBoolean()).isTrue();
        assertThat(ids(httpGet("/api/v1/partners", viewerToken))).contains(partnerId);

        httpPut("/api/v1/partners/" + partnerId, viewerToken, updatePayload("PT3-READ", "Hijacked", 0))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        httpPut("/api/v1/partners/" + partnerId + "/status", viewerToken, Map.of("status", "SUSPENDED"))
                .andExpect(status().isForbidden());

        // users of other organizations cannot even see it — administrators included
        httpGet("/api/v1/partners/" + partnerId, foreignToken)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        httpGet("/api/v1/partners/" + partnerId, foreignAdminToken).andExpect(status().isNotFound());
        assertThat(ids(httpGet("/api/v1/partners", foreignAdminToken))).doesNotContain(partnerId);
        httpPut("/api/v1/partners/" + partnerId, foreignAdminToken, updatePayload("PT3-READ", "X", 0))
                .andExpect(status().isNotFound());
    }

    @Test
    void updatesRequireTheVersionThatWasLoaded() throws Exception {
        Long partnerId = createPartnerId(managerToken, "PT3-VER", "Versioned Partner");
        String path = "/api/v1/partners/" + partnerId;

        JsonNode first = json(httpPut(path, managerToken, updatePayload("PT3-VER", "Renamed", 0))
                .andExpect(status().isOk()).andReturn());
        assertThat(first.get("name").asText()).isEqualTo("Renamed");
        assertThat(first.get("version").asLong()).isEqualTo(1L);

        httpPut(path, managerToken, updatePayload("PT3-VER", "Stale", 0))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("VERSION_CONFLICT"));

        Map<String, Object> withoutVersion = updatePayload("PT3-VER", "No version", 0);
        withoutVersion.remove("version");
        httpPut(path, managerToken, withoutVersion)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    // -- status lifecycle ------------------------------------------------------------------------

    @Test
    void statusLifecycleIsEnforced() throws Exception {
        Long partnerId = createPartnerId(managerToken, "PT3-LIFE", "Lifecycle Steel");
        String path = "/api/v1/partners/" + partnerId;

        assertThat(json(httpPut(path + "/status", managerToken, Map.of("status", "SUSPENDED"))
                .andExpect(status().isOk()).andReturn()).get("status").asText()).isEqualTo("SUSPENDED");
        assertThat(json(httpPut(path + "/status", managerToken, Map.of("status", "ACTIVE"))
                .andExpect(status().isOk()).andReturn()).get("status").asText()).isEqualTo("ACTIVE");
        assertThat(json(httpPut(path + "/status", managerToken, Map.of("status", "BLACKLISTED"))
                .andExpect(status().isOk()).andReturn()).get("contractable").asBoolean()).isFalse();

        // blacklisted partners are frozen — the request carries the CURRENT version so that
        // the optimistic-locking check passes and the state rule is what rejects the edit
        long currentVersion = json(httpGet(path, managerToken).andExpect(status().isOk()).andReturn())
                .get("version").asLong();
        httpPut(path, managerToken, updatePayload("PT3-LIFE", "Late edit", currentVersion))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATE"));
        httpPost(path + "/contacts", managerToken, Map.of("name", "Wang"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATE"));

        // blacklist can only be lifted to SUSPENDED, never directly to ACTIVE
        httpPut(path + "/status", managerToken, Map.of("status", "ACTIVE"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATE"));
        assertThat(json(httpPut(path + "/status", managerToken, Map.of("status", "SUSPENDED"))
                .andExpect(status().isOk()).andReturn()).get("status").asText()).isEqualTo("SUSPENDED");

        httpPut(path + "/status", managerToken, Map.of("status", "UNKNOWN"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    // -- contacts -------------------------------------------------------------------------------

    @Test
    void contactsAreManagedWithASinglePrimary() throws Exception {
        Long partnerId = createPartnerId(managerToken, "PT3-CONTACT", "Contactful");
        String contactsPath = "/api/v1/partners/" + partnerId + "/contacts";

        JsonNode first = create(contactsPath, managerToken,
                contactPayload("Wang", "Sales", "wang@acme.cn", null, true));
        Long firstId = first.get("id").asLong();
        assertThat(first.get("isPrimary").asBoolean()).isTrue();

        // a second primary demotes the first
        JsonNode second = create(contactsPath, managerToken,
                contactPayload("Li", "Logistics", "li@acme.cn", null, true));
        Long secondId = second.get("id").asLong();
        JsonNode members = json(httpGet(contactsPath, viewerToken).andExpect(status().isOk()).andReturn());
        assertThat(primaryNames(members)).containsExactly("Li");

        // update without primary keeps the current primary
        httpPut(contactsPath + "/" + firstId, managerToken, contactPayload("Wang Wei", "Key account", null, null, false))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Wang Wei"));
        assertThat(primaryNames(json(httpGet(contactsPath, viewerToken).andReturn()))).containsExactly("Li");

        // promoting the first demotes the second
        httpPut(contactsPath + "/" + firstId, managerToken,
                contactPayload("Wang Wei", "Key account", null, "13900000000", true))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isPrimary").value(true));
        assertThat(primaryNames(json(httpGet(contactsPath, viewerToken).andReturn()))).containsExactly("Wang Wei");

        httpDelete(contactsPath + "/" + secondId, managerToken).andExpect(status().isNoContent());
        httpDelete(contactsPath + "/" + secondId, managerToken).andExpect(status().isNotFound());
        assertThat(idsOfContacts(json(httpGet(contactsPath, viewerToken).andReturn()))).containsExactly(firstId);
    }

    // -- listing ----------------------------------------------------------------------------------

    @Test
    void administratorsCanFilterByKeywordTypeAndStatus() throws Exception {
        Long supplier = createPartnerId(managerToken, "PT3-F-A", "Alpha Supplier", "SUPPLIER");
        Long consultant = createPartnerId(managerToken, "PT3-F-B", "Beta Consultant", "CONSULTANT");
        httpPut("/api/v1/partners/" + consultant + "/status", managerToken, Map.of("status", "SUSPENDED"))
                .andExpect(status().isOk());

        ResultActions betaSearch = httpGet("/api/v1/partners?keyword=Beta", adminToken);
        assertThat(ids(betaSearch)).containsExactly(consultant);
        assertThat(ids(httpGet("/api/v1/partners?type=CONSULTANT", adminToken))).contains(consultant);
        assertThat(ids(httpGet("/api/v1/partners?type=CONSULTANT", adminToken))).doesNotContain(supplier);
        assertThat(ids(httpGet("/api/v1/partners?keyword=PT3-F&status=SUSPENDED", adminToken)))
                .containsExactly(consultant);
        httpGet("/api/v1/partners?type=BOGUS", adminToken).andExpect(status().isBadRequest());
    }

    // -- helpers -----------------------------------------------------------------------------------

    private Long createUser(String username, String fullName, String role, long organizationId) throws Exception {
        JsonNode body = create("/api/v1/users", adminToken, Map.of(
                "username", username,
                "password", PASSWORD,
                "fullName", fullName,
                "organizationId", organizationId,
                "roleCodes", List.of(role)));
        return body.get("id").asLong();
    }

    private Long createPartnerId(String token, String code, String name) throws Exception {
        return id(create("/api/v1/partners", token, partnerPayload(code, name)));
    }

    private Long createPartnerId(String token, String code, String name, String type) throws Exception {
        Map<String, Object> payload = partnerPayload(code, name);
        payload.put("type", type);
        return id(create("/api/v1/partners", token, payload));
    }

    private static Map<String, Object> partnerPayload(String code, String name) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("code", code);
        payload.put("name", name);
        payload.put("type", "SUPPLIER");
        payload.put("taxNo", "91310000MA1FL0001X");
        payload.put("legalRep", "Zhang San");
        payload.put("contactPhone", "13800000000");
        payload.put("address", "No. 1 Industrial Road, Shanghai");
        payload.put("bankName", "Bank of China");
        payload.put("bankAccount", "4563571234567890");
        return payload;
    }

    private static Map<String, Object> contactPayload(String name, String position, Object email, String phone,
                                                      boolean isPrimary) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("name", name);
        payload.put("position", position);
        if (email != null) {
            payload.put("email", email);
        }
        if (phone != null) {
            payload.put("phone", phone);
        }
        payload.put("isPrimary", isPrimary);
        return payload;
    }

    private static Map<String, Object> updatePayload(String code, String name, long version) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("version", version);
        payload.put("code", code);
        payload.put("name", name);
        payload.put("type", "SUPPLIER");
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

    private static List<Long> idsOfContacts(JsonNode array) {
        return StreamSupport.stream(array.spliterator(), false)
                .map(node -> node.get("id").asLong()).toList();
    }

    private static List<String> primaryNames(JsonNode contacts) {
        return StreamSupport.stream(contacts.spliterator(), false)
                .filter(node -> node.get("isPrimary").asBoolean())
                .map(node -> node.get("name").asText()).toList();
    }
}
