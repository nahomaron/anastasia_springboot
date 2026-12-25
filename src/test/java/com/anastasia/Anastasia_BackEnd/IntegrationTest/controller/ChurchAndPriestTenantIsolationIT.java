package com.anastasia.Anastasia_BackEnd.IntegrationTest.controller;

import com.anastasia.Anastasia_BackEnd.AnastasiaBackEndApplication;
import com.anastasia.Anastasia_BackEnd.Api.config.PostgresTestContainer;
import com.anastasia.Anastasia_BackEnd.TestDataUtil;
import com.anastasia.Anastasia_BackEnd.common.utils.RateLimiterService;
import com.anastasia.Anastasia_BackEnd.core.auth.dto.AuthenticationRequest;
import com.anastasia.Anastasia_BackEnd.core.auth.repository.RoleRepository;
import com.anastasia.Anastasia_BackEnd.core.auth.repository.UserRepository;
import com.anastasia.Anastasia_BackEnd.core.auth.role.Role;
import com.anastasia.Anastasia_BackEnd.modules.registration.model.church.ChurchEntity;
import com.anastasia.Anastasia_BackEnd.modules.registration.model.priest.PriestEntity;
import com.anastasia.Anastasia_BackEnd.modules.registration.model.priest.PriestStatus;
import com.anastasia.Anastasia_BackEnd.modules.registration.model.tenant.TenantEntity;
import com.anastasia.Anastasia_BackEnd.modules.registration.repository.ChurchRepository;
import com.anastasia.Anastasia_BackEnd.modules.registration.repository.PriestRepository;
import com.anastasia.Anastasia_BackEnd.modules.registration.repository.TenantRepository;
import com.anastasia.Anastasia_BackEnd.modules.users.model.UserEntity;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.transaction.Transactional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(classes = AnastasiaBackEndApplication.class)
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Transactional
class ChurchAndPriestTenantIsolationIT extends PostgresTestContainer {

    private static final String PASSWORD = TestDataUtil.TEST_PASSWORD;

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private TenantRepository tenantRepository;
    @Autowired private ChurchRepository churchRepository;
    @Autowired private PriestRepository priestRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @MockitoBean private RateLimiterService rateLimiterService;

    private TenantEntity ownTenant;
    private TenantEntity otherTenant;
    private PriestEntity ownPriest;
    private PriestEntity otherPriest;
    private String adminToken;

    @BeforeEach
    void setUp() throws Exception {
        when(rateLimiterService.tryConsume(anyString(), anyLong(), any(Duration.class))).thenReturn(true);
        ownTenant = createTenant();
        otherTenant = createTenant();
        ownPriest = createPriest(ownTenant);
        otherPriest = createPriest(otherTenant);
        adminToken = login(createUser(ownTenant, "PRIMARY_ADMIN"));
    }

    @Test
    void adminReadsAndUpdatesOwnChurchOnly() throws Exception {
        Long own = ownTenant.getChurch().getChurchId();
        Long other = otherTenant.getChurch().getChurchId();
        String originalName = otherTenant.getChurch().getChurchName();
        String body = objectMapper.writeValueAsString(TestDataUtil.createTestChurchDTO());

        mockMvc.perform(as(adminToken, get("/api/v1/churches/{id}", own))).andExpect(status().isOk());
        mockMvc.perform(as(adminToken, get("/api/v1/churches/{id}", other))).andExpect(status().isNotFound());
        mockMvc.perform(as(adminToken, get("/api/v1/churches/{id}/profile", other))).andExpect(status().isNotFound());
        mockMvc.perform(as(adminToken, put("/api/v1/churches/{id}", own)).content(body)).andExpect(status().isOk());
        mockMvc.perform(as(adminToken, put("/api/v1/churches/{id}", other)).content(body)).andExpect(status().isNotFound());

        assertThat(churchRepository.findById(other).orElseThrow().getChurchName()).isEqualTo(originalName);
    }

    @Test
    void priestListAndDetailStayInsideTheTenant() throws Exception {
        mockMvc.perform(as(adminToken, get("/api/v1/priests?size=200")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$..priestNumber", hasItem(ownPriest.getPriestNumber())))
                .andExpect(jsonPath("$..priestNumber", not(hasItem(otherPriest.getPriestNumber()))));
        mockMvc.perform(as(adminToken, get("/api/v1/priests/{id}", ownPriest.getId()))).andExpect(status().isOk());
        mockMvc.perform(as(adminToken, get("/api/v1/priests/{id}", otherPriest.getId()))).andExpect(status().isNotFound());
    }

    @Test
    void priestUpdateAndDeleteStayInsideTheTenant() throws Exception {
        String body = "{\"firstName\":\"Changed\"}";
        mockMvc.perform(as(adminToken, patch("/api/v1/priests/{id}", ownPriest.getId())).content(body))
                .andExpect(status().isAccepted());
        mockMvc.perform(as(adminToken, patch("/api/v1/priests/{id}", otherPriest.getId())).content(body))
                .andExpect(status().isNotFound());
        mockMvc.perform(as(adminToken, post("/api/v1/priests/delete/{id}", otherPriest.getId())))
                .andExpect(status().isNotFound());

        PriestEntity untouched = priestRepository.findById(otherPriest.getId()).orElseThrow();
        assertThat(untouched.getFirstName()).isEqualTo("Abune");
        mockMvc.perform(as(adminToken, post("/api/v1/priests/delete/{id}", ownPriest.getId())))
                .andExpect(status().isOk());
    }

    @Test
    void byChurchListingHidesPrivateFieldsFromOutsidersAndPlainMembers() throws Exception {
        String memberToken = login(createUser(ownTenant, "MEMBER"));

        assertPrivateFieldsHidden(adminToken, otherTenant.getChurch().getChurchId());
        assertPrivateFieldsHidden(memberToken, ownTenant.getChurch().getChurchId());
        mockMvc.perform(as(adminToken, get("/api/v1/priests/church/{id}", ownTenant.getChurch().getChurchId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].phoneNumber").value(ownPriest.getPhoneNumber()))
                .andExpect(jsonPath("$[0].birthdate").value("1970-01-01"));
    }

    private void assertPrivateFieldsHidden(String token, Long churchId) throws Exception {
        for (String path : new String[]{"/api/v1/priests/church/{id}", "/api/v1/priests/church/{id}/active"}) {
            mockMvc.perform(as(token, get(path, churchId)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].id").exists())
                    .andExpect(jsonPath("$[0].priestNumber").exists())
                    .andExpect(jsonPath("$[0].firstName").value("Abune"))
                    .andExpect(jsonPath("$[0].phoneNumber").isEmpty())
                    .andExpect(jsonPath("$[0].birthdate").isEmpty())
                    .andExpect(jsonPath("$[0].priesthoodCardId").isEmpty())
                    .andExpect(jsonPath("$[0].priesthoodCardScan").isEmpty())
                    .andExpect(jsonPath("$[0].address").isEmpty());
        }
    }

    private MockHttpServletRequestBuilder as(String token, MockHttpServletRequestBuilder request) {
        return request.with(csrf())
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON);
    }

    private TenantEntity createTenant() {
        TenantEntity tenant = TestDataUtil.createTestTenantEntity();
        tenant.setSlug("tenant-" + UUID.randomUUID());
        tenant.setOwnerEmail(uniqueEmail());
        tenant.setBillingEmail(uniqueEmail());
        TenantEntity saved = tenantRepository.save(tenant);
        ChurchEntity church = churchRepository.save(TestDataUtil.createTestChurchEntity(saved));
        saved.assignChurch(church);
        return tenantRepository.save(saved);
    }

    private PriestEntity createPriest(TenantEntity tenant) {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        return priestRepository.save(PriestEntity.builder()
                .priestNumber("K" + suffix)
                .user(createUser(tenant, "PRIEST"))
                .church(tenant.getChurch())
                .churchNumber(tenant.getChurch().getChurchNumber())
                .status(PriestStatus.ACTIVE)
                .firstName("Abune").fatherName("Paulos").grandFatherName("Tesfa")
                .phoneNumber("+1555" + suffix)
                .priesthoodCardId("card-" + suffix)
                .priesthoodCardScan("scan-" + suffix)
                .birthdate("1970-01-01")
                .isActive(true)
                .build());
    }

    private UserEntity createUser(TenantEntity tenant, String roleName) {
        Role role = roleRepository.findByRoleName(roleName)
                .orElseThrow(() -> new IllegalStateException("Role not seeded: " + roleName));
        UserEntity user = TestDataUtil.createTestUserEntityA();
        user.setEmail(uniqueEmail());
        user.setPassword(passwordEncoder.encode(PASSWORD));
        user.setRoles(Set.of(role));
        user.assignTenant(tenant);
        user.setEmailVerifiedAt(Instant.now());
        user.setVerified(true);
        return userRepository.save(user);
    }

    private String login(UserEntity user) throws Exception {
        String response = mockMvc.perform(post("/api/v1/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AuthenticationRequest(user.getEmail(), PASSWORD))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).get("accessToken").asText();
    }

    private String uniqueEmail() {
        return "user." + UUID.randomUUID() + "@example.com";
    }
}
