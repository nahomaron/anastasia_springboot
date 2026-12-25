package com.anastasia.Anastasia_BackEnd.IntegrationTest.controller;

import com.anastasia.Anastasia_BackEnd.modules.registration.model.tenant.TenantEntity;
import com.anastasia.Anastasia_BackEnd.modules.registration.repository.TenantRepository;
import com.anastasia.Anastasia_BackEnd.core.auth.repository.UserRepository;
import java.util.UUID;
import com.anastasia.Anastasia_BackEnd.AnastasiaBackEndApplication;
import com.anastasia.Anastasia_BackEnd.TestDataUtil;
import com.anastasia.Anastasia_BackEnd.Api.config.PostgresTestContainer;
import com.anastasia.Anastasia_BackEnd.Api.utils.TestDataSeeder;
import com.anastasia.Anastasia_BackEnd.common.utils.RateLimiterService;
import com.anastasia.Anastasia_BackEnd.core.auth.dto.AuthenticationRequest;
import com.anastasia.Anastasia_BackEnd.modules.users.model.UserDTO;
import com.anastasia.Anastasia_BackEnd.core.auth.token.Token;
import com.anastasia.Anastasia_BackEnd.modules.users.model.UserEntity;
import com.anastasia.Anastasia_BackEnd.core.auth.repository.TokenRepository;
import com.anastasia.Anastasia_BackEnd.core.auth.service.AuthService;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import jakarta.transaction.Transactional;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import java.time.Duration;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Epic("Integration Tests")
@Feature("Internal Layer")
@SpringBootTest(classes = AnastasiaBackEndApplication.class)
@ActiveProfiles("test")
@Import(TestDataSeeder.class)
//@ExtendWith(SpringExtension.class)
//@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@AutoConfigureMockMvc
@Transactional
public class AuthControllerIT extends PostgresTestContainer {


    private final MockMvc mockMvc;
    private final ObjectMapper objectMapper;
    private final TokenRepository tokenRepository;
    private final AuthService authService;

    @Autowired
    private TestDataSeeder testDataSeeder;

    @Autowired
    private TenantRepository tenantRepository;

    @Autowired
    private UserRepository userRepository;

    @MockitoBean
    private RateLimiterService rateLimiterService;


    @BeforeEach
    void setUp() {
        Mockito.reset(rateLimiterService);
        testDataSeeder.createAdminUser();
        testDataSeeder.createMember("Nahom");
        when(rateLimiterService.tryConsume(Mockito.anyString(), Mockito.anyLong(), Mockito.any(Duration.class))).thenReturn(true);
    }

    @Autowired
    public AuthControllerIT(MockMvc mockMvc, ObjectMapper objectMapper, TokenRepository tokenRepository, AuthService authService) {
        this.mockMvc = mockMvc;
        this.objectMapper = objectMapper;
        this.tokenRepository = tokenRepository;
        this.authService = authService;
    }

    @Test
    public void testThatSignUpSuccessfullyReturns201Created() throws Exception {
        UserDTO testUserDTOA = TestDataUtil.createTestUserDTO();
        String userJson = objectMapper.writeValueAsString(testUserDTOA);
        mockMvc.perform(
                post("/api/v1/auth/sign-up")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(userJson)
        ).andExpect(
                status().isCreated()
        );
    }

    @Test
    public void signingUpThroughAnInvitationLinkJoinsTheInvitingChurch() throws Exception {
        TenantEntity tenant = TestDataUtil.createTestTenantEntity();
        tenant.setSlug("tenant-" + UUID.randomUUID());
        tenant.setOwnerEmail("owner." + UUID.randomUUID() + "@example.com");
        UUID tenantId = tenantRepository.save(tenant).getId();
        UserDTO invited = TestDataUtil.createTestUserDTO();

        mockMvc.perform(post("/api/v1/auth/sign-up")
                        .with(csrf())
                        .header("X-Tenant-Id", tenantId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invited)))
                .andExpect(status().isCreated());

        assertThat(userRepository.findByEmail(invited.getEmail()).orElseThrow().getTenantId()).isEqualTo(tenantId);
    }

    @Test
    public void testThatLoginReturnsHttpStatus200OnSuccess() throws Exception {
        AuthenticationRequest testAuth = new AuthenticationRequest(
                TestDataSeeder.ADMIN_EMAIL,
                TestDataSeeder.ADMIN_PASSWORD
        );
        String testAuthJson = objectMapper.writeValueAsString(testAuth);

        mockMvc.perform(
                    post("/api/v1/auth/login")
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(testAuthJson)
                )
                .andExpect(
                        status().isOk()
                );
    }

    @Test
    public void testThatHttpBasicAuthenticationIsRejected() throws Exception {
        String basicCredentials = Base64.getEncoder()
                .encodeToString((TestDataSeeder.ADMIN_EMAIL + ":" + TestDataSeeder.ADMIN_PASSWORD)
                        .getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(
                        MockMvcRequestBuilders.get("/api/v1/users/dashboard")
                                .header("Authorization", "Basic " + basicCredentials)
                )
                .andExpect(status().isUnauthorized());
    }

    @Test
    public void testThatActivateAccountReturnsHttpStatus200Ok() throws Exception {
        UserDTO testUserDTOA = TestDataUtil.createTestUserDTO();
        String userJson = objectMapper.writeValueAsString(testUserDTOA);

        mockMvc.perform(
                post("/api/v1/auth/sign-up")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(userJson)
        ).andExpect(
                status().isCreated()
        );

        String verificationTokenCode = fetchActivationToken(testUserDTOA.getEmail());

        mockMvc.perform(
                MockMvcRequestBuilders.get("/api/v1/auth/activate-account")
                        .param("token", verificationTokenCode)
                        .param("email", testUserDTOA.getEmail())
        ).andExpect(
                status().isOk()
        );
    }

    @Test
    public void testFullAuthFlow() throws Exception {

        UserDTO testUserDTOA = TestDataUtil.createTestUserDTO();
        String userJson = objectMapper.writeValueAsString(testUserDTOA);

        mockMvc.perform(
                post("/api/v1/auth/sign-up")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(userJson)
        ).andExpect(
                status().isCreated()
        );

        String verificationTokenCode = fetchActivationToken(testUserDTOA.getEmail());

        mockMvc.perform(
                MockMvcRequestBuilders.get("/api/v1/auth/activate-account")
                        .param("token", verificationTokenCode)
                        .param("email", testUserDTOA.getEmail())
        ).andExpect(
                status().isOk()
        );


        AuthenticationRequest testAuth = TestDataUtil.createTestAuthenticationRequest(testUserDTOA.getEmail());
        String testAuthJson = objectMapper.writeValueAsString(testAuth);

        mockMvc.perform(
                        post("/api/v1/auth/login")
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(testAuthJson)
                )
                .andExpect(
                        status().isOk()
                );


    }

    @Test
    public void testThatRefreshTokenReturnsHttpStatus200Ok() throws Exception {
        when(rateLimiterService.tryConsume(eq("127.0.0.1"), eq(5L), eq(Duration.ofMinutes(1))))
                .thenReturn(true);
        Cookie refreshTokenCookie = loginAndGetRefreshCookie(TestDataSeeder.ADMIN_EMAIL, TestDataSeeder.ADMIN_PASSWORD);
        // should allow requests with in the limit
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/auth/refresh-token")
                            .with(csrf())
                            .cookie(refreshTokenCookie)
                            .contentType(MediaType.APPLICATION_JSON))
                    .andExpect(status().isOk());
        }
    }

    @Test
    public void testRefreshToken_TooManyRequests() throws Exception {

        when(rateLimiterService.tryConsume(eq("127.0.0.1"), eq(5L), eq(Duration.ofMinutes(1))))
                .thenReturn(true, true, true, true, true, false);
        Cookie refreshTokenCookie = loginAndGetRefreshCookie(TestDataSeeder.ADMIN_EMAIL, TestDataSeeder.ADMIN_PASSWORD);

        for (int i = 0; i < 5; i++) {
            mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/auth/refresh-token")
                            .with(csrf())
                            .cookie(refreshTokenCookie)
                            .contentType(MediaType.APPLICATION_JSON))
                    .andExpect(status().isOk());
        }

        // 6th request should be blocked
        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/auth/refresh-token")
                        .with(csrf())
                        .cookie(refreshTokenCookie)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isTooManyRequests()) // 429
                .andExpect(jsonPath("$.message").value("Too many requests, try again later"));
    }

    private String fetchActivationToken(String email) throws Exception {
        MvcResult result = mockMvc.perform(
                        MockMvcRequestBuilders.get("/api/v1/auth/test/activation-token")
                                .header("X-Test-Helper-Secret", "anastasia-api-test-helper-secret")
                                .param("email", email)
                )
                .andExpect(status().isOk())
                .andReturn();

        return result.getResponse().getContentAsString().trim();
    }

    private Cookie loginAndGetRefreshCookie(String email, String password) throws Exception {
        AuthenticationRequest testAuth = new AuthenticationRequest(email, password);
        String testAuthJson = objectMapper.writeValueAsString(testAuth);

        MvcResult result = mockMvc.perform(
                        post("/api/v1/auth/login")
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(testAuthJson)
                )
                .andExpect(status().isOk())
                .andReturn();

        Cookie refreshTokenCookie = result.getResponse().getCookie("anastasia_refresh_token");
        if (refreshTokenCookie == null) {
            throw new IllegalStateException("Refresh token cookie was not set by login");
        }
        return refreshTokenCookie;
    }

}
