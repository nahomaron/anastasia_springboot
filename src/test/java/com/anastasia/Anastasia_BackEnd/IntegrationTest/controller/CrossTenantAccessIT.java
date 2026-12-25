package com.anastasia.Anastasia_BackEnd.IntegrationTest.controller;

import com.anastasia.Anastasia_BackEnd.AnastasiaBackEndApplication;
import com.anastasia.Anastasia_BackEnd.Api.config.PostgresTestContainer;
import com.anastasia.Anastasia_BackEnd.TestDataUtil;
import com.anastasia.Anastasia_BackEnd.core.auth.principal.UserPrincipal;
import com.anastasia.Anastasia_BackEnd.core.auth.repository.RoleRepository;
import com.anastasia.Anastasia_BackEnd.core.auth.repository.UserRepository;
import com.anastasia.Anastasia_BackEnd.core.auth.role.Role;
import com.anastasia.Anastasia_BackEnd.modules.registration.model.church.ChurchEntity;
import com.anastasia.Anastasia_BackEnd.modules.registration.model.tenant.TenantEntity;
import com.anastasia.Anastasia_BackEnd.modules.registration.repository.ChurchRepository;
import com.anastasia.Anastasia_BackEnd.modules.registration.repository.TenantRepository;
import com.anastasia.Anastasia_BackEnd.modules.users.model.UserEntity;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

/**
 * Calls every endpoint that takes the ID of a record with the ID of another church's record.
 * A new endpoint is covered as soon as it exists; an ID this test does not know yet makes it fail.
 */
@SpringBootTest(classes = AnastasiaBackEndApplication.class)
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Transactional
class CrossTenantAccessIT extends PostgresTestContainer {

    /** These ignore an ID they cannot find in the caller's church, or show a public directory (see ChurchAndPriestTenantIsolationIT). */
    private static final Set<String> ANSWERS_WITHOUT_TOUCHING_THE_RECORD = Set.of(
            "DELETE /api/v1/registrar/members/{memberId}",
            "DELETE /api/v1/registrar/children/{memberId}",
            "PATCH /api/v1/membership-cards/members/{memberId}/revoke",
            "GET /api/v1/priests/church/{churchId}",
            "GET /api/v1/priests/church/{churchId}/active");
    /** These answer with an empty page. */
    private static final Set<String> LISTS_FOR_ANOTHER_PRIEST = Set.of(
            "GET /api/v1/priests/{priestNumber}/members",
            "GET /api/v1/priests/{priestNumber}/members/pending",
            "GET /api/v1/priests/{priestNumber}/children");
    private static final Pattern VARIABLE = Pattern.compile("\\{(\\w+)}");

    @Autowired private MockMvc mockMvc;
    @Autowired @Qualifier("requestMappingHandlerMapping") private RequestMappingHandlerMapping mappings;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private EntityManager em;
    @Autowired private TenantRepository tenantRepository;
    @Autowired private ChurchRepository churchRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;

    private TenantEntity otherTenant;
    private UserEntity otherUser;
    private UserPrincipal outsider;
    private UserPrincipal insider;
    private final Map<String, Object> seeded = new LinkedHashMap<>();
    /** Path variable, or path prefix plus variable where one name means different records, to the other church's ID. */
    private final Map<String, Object> otherIds = new LinkedHashMap<>();

    @BeforeEach
    void setUp() {
        outsider = principal(createUser(createTenant()));
        otherTenant = createTenant();
        otherUser = createUser(otherTenant);
        insider = principal(otherUser);
        seedOtherChurch();
    }

    @Test
    void anotherChurchsRecordsCannotBeReadOrChangedById() throws Exception {
        List<Endpoint> endpoints = endpoints();
        assertThat(endpoints).hasSizeGreaterThan(100);
        List<String> leaks = new ArrayList<>();
        Map<String, String> before = snapshot();

        for (Endpoint endpoint : endpoints) {
            MockHttpServletResponse response = call(endpoint, outsider, "{}");
            if (response.getStatus() < 400 && !ANSWERS_WITHOUT_TOUCHING_THE_RECORD.contains(endpoint.toString())
                    && !(LISTS_FOR_ANOTHER_PRIEST.contains(endpoint.toString())
                            && response.getContentAsString().startsWith("{\"content\":[],"))) {
                leaks.add(endpoint + " answered " + response.getStatus());
            }
            Map<String, String> after = snapshot();
            if (!after.equals(before)) {
                leaks.add(endpoint + " changed the record");
                before = after;
            }
        }

        assertThat(leaks).isEmpty();
    }

    /** Without this, a broken sample record would make the test above pass for the wrong reason. */
    @Test
    void theSameRecordsAreVisibleToTheirOwnChurch() throws Exception {
        for (String path : List.of("accounting/accounts/{id}", "accounting/funds/{id}", "accounting/transactions/{transactionId}",
                "appointments/{appointmentId}", "churches/{churchId}", "events/{eventId}", "groups/{groupId}",
                "marriage-cases/{caseId}", "marriage-cases/{caseId}/notes", "payments/{id}", "payments/subscriptions/{id}",
                "priests/{priestId}", "registrar/children/{memberId}", "registrar/members/{memberId}", "staff/{staffId}",
                "users/{userId}")) {
            Endpoint endpoint = new Endpoint(HttpMethod.GET, "/api/v1/" + path, resolve("/api/v1/" + path, new TreeSet<>()));
            assertThat(call(endpoint, insider, "{}").getStatus()).as(path).isEqualTo(200);
        }
    }

    @Test
    void anEventListsItsManagers() throws Exception {
        String path = "/api/v1/events/{eventId}/managers";
        Endpoint managers = new Endpoint(HttpMethod.GET, path, resolve(path, new TreeSet<>()));
        jdbc.update("insert into event_managers (event_id, user_id, role) values (?, ?, 'ORGANIZER')",
                otherIds.get("eventId"), insider.getUserUuid());

        MockHttpServletResponse response = call(managers, insider, "");
        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(response.getContentAsString()).contains(insider.getUserUuid().toString(), "ORGANIZER", "\"eventId\":" + otherIds.get("eventId"));
    }

    @Test
    void anotherChurchsMarriageCertificatesStayPrivate() throws Exception {
        String certificateNumber = jdbc.queryForObject("select certificate_number from marriage_certificates where id = ?",
                String.class, otherIds.get("certificateId"));
        String registry = "/api/v1/marriage-certificates/registry";
        Endpoint list = new Endpoint(HttpMethod.GET, registry, registry);
        String amend = "/api/v1/marriage-certificates/{certificateId}/amendments";
        Endpoint amendment = new Endpoint(HttpMethod.POST, amend, resolve(amend, new TreeSet<>()));
        String body = "{\"amendmentReason\":\"x\",\"amendmentSnapshotJson\":\"{}\"}";

        assertThat(call(list, insider, "").getContentAsString()).contains(certificateNumber);
        assertThat(call(list, outsider, "").getContentAsString()).doesNotContain(certificateNumber);
        assertThat(call(amendment, outsider, body).getStatus()).isEqualTo(404);
        assertThat(call(amendment, insider, body).getStatus()).isLessThan(300);
    }

    private MockHttpServletResponse call(Endpoint endpoint, UserPrincipal caller, String body) throws Exception {
        em.clear();
        return mockMvc.perform(request(endpoint.method(), endpoint.url())
                        .with(csrf()).with(user(caller))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andReturn().getResponse();
    }

    private Map<String, String> snapshot() {
        Map<String, String> rows = new LinkedHashMap<>();
        seeded.forEach((table, id) -> rows.put(table, String.join("", jdbc.queryForList(
                "select md5(t::text) from " + table + " t where t." + primaryKey(table) + " = ?", String.class, id))));
        return rows;
    }

    private List<Endpoint> endpoints() {
        List<Endpoint> endpoints = new ArrayList<>();
        Set<String> unknown = new TreeSet<>();
        for (RequestMappingInfo info : mappings.getHandlerMethods().keySet()) {
            for (String path : info.getPatternValues()) {
                if (!path.contains("{") || !path.startsWith("/api/v1/") || path.startsWith("/api/v1/platform/")
                        || path.contains("/test")) {
                    continue;
                }
                for (RequestMethod method : info.getMethodsCondition().getMethods()) {
                    String query = info.getParamsCondition().getExpressions().stream()
                            .map(Object::toString).collect(Collectors.joining("&"));
                    String url = resolve(path, unknown) + (query.isEmpty() ? "" : "?" + query);
                    endpoints.add(new Endpoint(method.asHttpMethod(), path, url));
                }
            }
        }
        assertThat(unknown).as("Endpoints with an ID that this test has no sample for: add one to otherIds").isEmpty();
        return endpoints;
    }

    private String resolve(String path, Set<String> unknown) {
        Matcher matcher = VARIABLE.matcher(path);
        StringBuilder url = new StringBuilder();
        while (matcher.find()) {
            String name = matcher.group(1);
            Object value = otherIds.entrySet().stream()
                    .filter(e -> e.getKey().equals(name) || (e.getKey().endsWith("{" + name + "}") && path.startsWith(e.getKey())))
                    .map(Map.Entry::getValue).findFirst().orElse(null);
            if (value == null) {
                unknown.add(path);
                value = "0";
            }
            matcher.appendReplacement(url, value.toString());
        }
        return matcher.appendTail(url).toString();
    }

    private void seedOtherChurch() {
        Long church = otherTenant.getChurch().getChurchId();
        UUID user = otherUser.getUuid();
        otherIds.put("tenantId", otherTenant.getId());
        otherIds.put("userId", user);
        otherIds.put("managerId", user);
        otherIds.put("churchId", church);
        otherIds.put("/api/v1/accounting/accounts/{id}", insert("accounting_accounts", Map.of()));
        otherIds.put("/api/v1/accounting/funds/{id}", insert("accounting_funds", Map.of()));
        otherIds.put("transactionId", insert("accounting_transactions", Map.of()));
        otherIds.put("appointmentId", insert("appointments", Map.of()));
        otherIds.put("entryId", insert("calendar_entries", Map.of()));
        otherIds.put("eventId", insert("events", Map.of("visibility", "ALL")));
        otherIds.put("groupId", insert("groups", Map.of()));
        otherIds.put("staffId", insert("staff", Map.of()));
        otherIds.put("priestId", insert("priests", Map.of("priest_number", "OTHER-PRIEST", "user_id", user)));
        otherIds.put("priestNumber", "OTHER-PRIEST");
        Object member = insert("members", Map.of());
        otherIds.put("/api/v1/registrar/children/{memberId}", insert("children", Map.of()));
        otherIds.put("memberId", member);
        otherIds.put("/api/v1/payments/subscriptions/{id}", insert("payment_subscriptions", Map.of("amount", 500, "currency", "USD")));
        otherIds.put("/api/v1/payments/{id}", insert("payment_intents", Map.of("amount", 500, "currency", "USD")));
        otherIds.put("roleId", insert("roles", Map.of("role_name", "OTHER_CHURCH_ROLE")));
        otherIds.put("notificationId", insert("notifications", Map.of("user_id", user)));
        Object marriage = insert("marriage_cases", Map.of());
        otherIds.put("caseId", marriage);
        otherIds.put("certificateId", insert("marriage_certificates", Map.of("marriage_case_id", marriage, "status", "ISSUED", "locked_snapshot_json", "{}")));
        // Values that are not records of a church, and records that are only reachable through one of the IDs above.
        otherIds.putAll(Map.of("partyRole", "BRIDE", "status", "PRESENT", "ownerType", "EVENT", "feature", "ACCOUNTING",
                "token", "not-a-token", "churchNumber", "no-such-church"));
        otherIds.put("ownerId", otherIds.get("eventId"));
        for (String name : List.of("requestId", "participantId", "relationshipId", "templateId")) {
            otherIds.put(name, name.equals("participantId") || name.equals("templateId") ? UUID.randomUUID() : 999_999_999);
        }
        for (String name : List.of("documentId", "impedimentId", "paymentId", "witnessId", "sessionId", "transferRequestId")) {
            otherIds.put(name, UUID.randomUUID());
        }
    }

    /** Inserts a row for the other church, filling every required column that has no override. */
    private Object insert(String table, Map<String, Object> overrides) {
        Map<String, Object> row = new LinkedHashMap<>();
        for (Map<String, Object> column : jdbc.queryForList("""
                select column_name, data_type, is_nullable, column_default, is_identity, character_maximum_length
                from information_schema.columns where table_schema = 'public' and table_name = ?
                """, table)) {
            String name = (String) column.get("column_name");
            boolean required = "NO".equals(column.get("is_nullable")) && column.get("column_default") == null
                    && "NO".equals(column.get("is_identity"));
            if (overrides.containsKey(name)) {
                row.put(name, overrides.get(name));
            } else if (name.equals("tenant_id")) {
                row.put(name, otherTenant.getId());
            } else if (name.equals("church_id")) {
                row.put(name, otherTenant.getChurch().getChurchId());
            } else if (required) {
                row.put(name, sampleValue(table, name, (String) column.get("data_type")));
            }
        }
        String columns = String.join(", ", row.keySet());
        String marks = row.keySet().stream().map(name -> "?").collect(Collectors.joining(", "));
        Object id = jdbc.queryForObject("insert into " + table + " (" + columns + ") values (" + marks + ") returning "
                + primaryKey(table), Object.class, row.values().toArray());
        seeded.put(table, id);
        return id;
    }

    private String primaryKey(String table) {
        return jdbc.queryForObject("""
                select a.attname from pg_index i join pg_attribute a on a.attrelid = i.indrelid and a.attnum = any(i.indkey)
                where i.indrelid = ?::regclass and i.indisprimary
                """, String.class, table);
    }

    private Object sampleValue(String table, String column, String type) {
        return switch (type) {
            case "uuid" -> column.endsWith("user_id") || column.endsWith("user_uuid") ? otherUser.getUuid() : UUID.randomUUID();
            case "boolean" -> false;
            case "date" -> java.sql.Date.valueOf("2030-01-01");
            case "timestamp with time zone", "timestamp without time zone" -> java.sql.Timestamp.valueOf("2030-01-01 10:00:00");
            case "bigint", "integer", "smallint", "numeric" -> 1_000_000 + (int) (Math.random() * 1_000_000);
            default -> jdbc.queryForList("""
                            select substring(pg_get_constraintdef(oid) from '''([A-Za-z_]+)''') from pg_constraint
                            where conrelid = ?::regclass and contype = 'c' and pg_get_constraintdef(oid) like ?
                            """, String.class, table, "%((" + column + ")::text%").stream().findFirst()
                    .orElse("x" + UUID.randomUUID().toString().substring(0, 7));
        };
    }

    private TenantEntity createTenant() {
        TenantEntity tenant = TestDataUtil.createTestTenantEntity();
        tenant.setSlug("tenant-" + UUID.randomUUID());
        tenant.setOwnerEmail("owner." + UUID.randomUUID() + "@example.com");
        TenantEntity saved = tenantRepository.save(tenant);
        ChurchEntity church = churchRepository.save(TestDataUtil.createTestChurchEntity(saved));
        saved.assignChurch(church);
        return tenantRepository.saveAndFlush(saved);
    }

    private UserEntity createUser(TenantEntity tenant) {
        UserEntity user = TestDataUtil.createTestUserEntityA();
        user.setEmail("user." + UUID.randomUUID() + "@example.com");
        user.setRoles(roles());
        user.assignTenant(tenant);
        user.setVerified(true);
        return userRepository.saveAndFlush(user);
    }

    private UserPrincipal principal(UserEntity user) {
        return new UserPrincipal(user, roles());
    }

    /** Everything a church can grant, so that only the tenant check can stop the call. */
    private Set<Role> roles() {
        Set<Role> roles = new LinkedHashSet<>();
        for (String name : List.of("OWNER", "PRIMARY_ADMIN", "PRIEST")) {
            roles.add(roleRepository.findByRoleName(name).orElseThrow());
        }
        return roles;
    }

    private record Endpoint(HttpMethod method, String path, String url) {
        @Override
        public String toString() {
            return method + " " + path;
        }
    }
}
