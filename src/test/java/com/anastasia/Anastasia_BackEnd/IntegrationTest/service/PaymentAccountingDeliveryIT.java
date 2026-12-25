package com.anastasia.Anastasia_BackEnd.IntegrationTest.service;

import com.anastasia.Anastasia_BackEnd.AnastasiaBackEndApplication;
import com.anastasia.Anastasia_BackEnd.TestDataUtil;
import com.anastasia.Anastasia_BackEnd.core.notification.channel.EmailNotificationService;
import com.anastasia.Anastasia_BackEnd.core.notification.template.EmailTemplateName;
import com.anastasia.Anastasia_BackEnd.core.outbox.OutboxPublisher;
import com.anastasia.Anastasia_BackEnd.modules.payments.application.usecase.CreatePaymentIntentUseCase;
import com.anastasia.Anastasia_BackEnd.modules.payments.application.usecase.HandleWebhookEventUseCase;
import com.anastasia.Anastasia_BackEnd.modules.payments.domain.events.PaymentEventType;
import com.anastasia.Anastasia_BackEnd.modules.payments.domain.model.PaymentPurpose;
import com.anastasia.Anastasia_BackEnd.modules.registration.model.tenant.TenantEntity;
import com.anastasia.Anastasia_BackEnd.modules.registration.repository.TenantRepository;
import com.anastasia.Anastasia_BackEnd.modules.payments.stripe.StripeClient;
import com.stripe.model.checkout.Session;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Runs the way production does: tables come only from the migrations, with production's own migration,
 * Kafka and relay settings.
 */
@SpringBootTest(classes = AnastasiaBackEndApplication.class)
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
@DirtiesContext
class PaymentAccountingDeliveryIT {

    @Container
    private static final PostgreSQLContainer<?> MIGRATED_DATABASE = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void useMigratedSchemaOnly(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MIGRATED_DATABASE::getJdbcUrl);
        registry.add("spring.datasource.username", MIGRATED_DATABASE::getUsername);
        registry.add("spring.datasource.password", MIGRATED_DATABASE::getPassword);
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "none");
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registry.add("spring.flyway.locations", () -> "classpath:db/migration");

        YamlPropertiesFactoryBean yaml = new YamlPropertiesFactoryBean();
        yaml.setResources(new ClassPathResource("application-prod.yml"));
        Properties production = yaml.getObject();
        for (String name : List.of("app.kafka.enabled", "outbox.relay.enabled", "spring.main.lazy-initialization")) {
            registry.add(name, () -> production.getProperty(name));
        }
        // The test profile has its own values for these, so a value missing from production must not fall back to them.
        registry.add("spring.flyway.enabled", () -> "true");
        for (String name : List.of("members_columns_sql", "children_columns_sql", "tenant_demo_template_sql",
                "tenant_workspace_lifecycle_sql", "normalize_priest_languages_sql")) {
            String key = "spring.flyway.placeholders." + name;
            registry.add(key, () -> production.getProperty(key, "missing_from_application_prod_yml;"));
        }
    }

    @Autowired private HandleWebhookEventUseCase webhook;
    @Autowired private CreatePaymentIntentUseCase createPaymentIntent;
    @Autowired private TenantRepository tenantRepository;
    @Autowired private OutboxPublisher outboxPublisher;
    @Autowired private JdbcTemplate jdbc;
    @MockitoBean private EmailNotificationService emailService;
    @MockitoBean private StripeClient stripeClient;

    private UUID tenantId;

    @BeforeEach
    void setUp() throws Exception {
        when(stripeClient.createCheckoutSession(anyString(), any(), anyLong(), anyString(), anyString(), anyString()))
                .thenAnswer(call -> {
                    Session session = new Session();
                    session.setId("cs_" + call.getArgument(0));
                    session.setUrl("https://checkout.example.com/" + call.getArgument(0));
                    return session;
                });
        TenantEntity tenant = TestDataUtil.createTestTenantEntity();
        tenant.setSlug("tenant-" + UUID.randomUUID());
        tenant.setOwnerEmail("owner." + UUID.randomUUID() + "@example.com");
        tenantId = tenantRepository.save(tenant).getId();
    }

    @Test
    void capturedPaymentIsPostedOnceAndReceiptedOnce() {
        String donor = "donor." + UUID.randomUUID() + "@example.com";
        UUID paymentId = createPayment(donor);

        capture(paymentId, "evt_1");
        capture(paymentId, "evt_1");
        capture(paymentId, "evt_2");

        awaitOutboxDrained();
        assertThat(ledgerTransactions(paymentId)).isEqualTo(1);
        Map<String, Object> totals = jdbc.queryForMap("""
                select sum(e.debit) as debit, sum(e.credit) as credit from accounting_ledger_entries e
                join accounting_transactions t on t.id = e.transaction_id where t.external_reference = ?
                """, paymentId.toString());
        assertThat((BigDecimal) totals.get("debit")).isEqualByComparingTo("100.00");
        assertThat((BigDecimal) totals.get("credit")).isEqualByComparingTo("100.00");
        verify(emailService, times(1)).sendEmail(
                eq(donor), anyString(), eq(EmailTemplateName.PAYMENT_RECEIPT), any(), eq(tenantId));
    }

    @Test
    void oneUndeliverableEventDoesNotBlockOrUndoTheOthers() {
        UUID paymentId = createPayment("donor." + UUID.randomUUID() + "@example.com");
        String badReference = UUID.randomUUID().toString();
        outboxPublisher.publish(PaymentEventType.PAYMENT_CAPTURED, tenantId, badReference,
                Map.of("paymentId", badReference, "purpose", "DONATION", "currency", "usd", "gross", 0));

        capture(paymentId, "evt_3");

        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> {
            assertThat(ledgerTransactions(paymentId)).isEqualTo(1);
            assertThat(outboxStatus(badReference)).isEqualTo("FAILED");
        });
        jdbc.update("delete from outbox_events where aggregate_id = ?", badReference);
    }

    @Test
    void oldBacklogIsPostedWithoutEmailingAnyone() {
        String donor = "donor." + UUID.randomUUID() + "@example.com";
        UUID paymentId = UUID.randomUUID();
        jdbc.update("""
                insert into outbox_events (id, aggregate_type, aggregate_id, tenant_id, type, payload, status, attempt_count, created_at, version)
                values (?, 'PaymentEventType', ?, ?, 'PAYMENT_CAPTURED', ?::jsonb, 'PENDING', 0, now() - interval '30 days', 0)
                """, UUID.randomUUID(), paymentId.toString(), tenantId, """
                {"paymentId":"%s","purpose":"TITHE","currency":"usd","gross":5000,"fees":0,"net":5000,"userEmail":"%s"}
                """.formatted(paymentId, donor));

        awaitOutboxDrained();
        assertThat(ledgerTransactions(paymentId)).isEqualTo(1);
        verify(emailService, never()).sendEmail(eq(donor), anyString(), any(EmailTemplateName.class), any(), any());
    }

    private UUID createPayment(String donor) {
        return createPaymentIntent.execute(tenantId, PaymentPurpose.DONATION, 10_000L, "USD",
                null, null, donor, null, UUID.randomUUID().toString()).getId();
    }

    private void capture(UUID paymentId, String eventId) {
        webhook.handleCaptured(paymentId, "pi_" + paymentId, 10_000L, 320L, 9_680L, "usd",
                eventId, "payment_intent.succeeded", Instant.now());
    }

    private void awaitOutboxDrained() {
        await().atMost(Duration.ofSeconds(20)).until(() -> jdbc.queryForObject(
                "select count(*) from outbox_events where status <> 'PUBLISHED'", Integer.class) == 0);
    }

    private int ledgerTransactions(UUID paymentId) {
        return jdbc.queryForObject("select count(*) from accounting_transactions where external_reference = ?",
                Integer.class, paymentId.toString());
    }

    private String outboxStatus(String aggregateId) {
        return jdbc.queryForObject("select status from outbox_events where aggregate_id = ?", String.class, aggregateId);
    }
}
