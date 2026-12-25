package com.anastasia.Anastasia_BackEnd.IntegrationTest.service;

import com.anastasia.Anastasia_BackEnd.AnastasiaBackEndApplication;
import com.anastasia.Anastasia_BackEnd.TestDataUtil;
import com.anastasia.Anastasia_BackEnd.core.notification.channel.EmailNotificationService;
import com.anastasia.Anastasia_BackEnd.core.notification.template.EmailTemplateName;
import com.anastasia.Anastasia_BackEnd.core.outbox.OutboxPublisher;
import com.anastasia.Anastasia_BackEnd.modules.payments.application.usecase.CreatePaymentIntentUseCase;
import com.anastasia.Anastasia_BackEnd.modules.payments.application.usecase.CreateSubscriptionUseCase;
import com.anastasia.Anastasia_BackEnd.modules.payments.application.usecase.HandleWebhookEventUseCase;
import com.anastasia.Anastasia_BackEnd.modules.payments.domain.events.PaymentEventType;
import com.anastasia.Anastasia_BackEnd.modules.payments.domain.model.PaymentPurpose;
import com.anastasia.Anastasia_BackEnd.modules.payments.domain.model.PaymentStatus;
import com.anastasia.Anastasia_BackEnd.modules.payments.repository.PaymentIntentRepository;
import com.anastasia.Anastasia_BackEnd.modules.payments.stripe.StripeWebhookVerifier;
import com.anastasia.Anastasia_BackEnd.modules.payments.web.controller.WebhookController;
import com.anastasia.Anastasia_BackEnd.modules.registration.model.tenant.TenantEntity;
import com.anastasia.Anastasia_BackEnd.modules.registration.repository.TenantRepository;
import com.anastasia.Anastasia_BackEnd.modules.payments.stripe.StripeClient;
import com.stripe.Stripe;
import com.stripe.model.Event;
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
import com.stripe.net.ApiResource;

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
    @MockitoBean private StripeWebhookVerifier signatureVerifier;
    @Autowired private WebhookController webhookEndpoint;
    @Autowired private CreateSubscriptionUseCase createSubscription;
    @Autowired private PaymentIntentRepository payments;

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
        when(stripeClient.createSubscriptionCheckoutSession(anyString(), any(), anyLong(), anyString(), anyString(), anyString()))
                .thenAnswer(call -> {
                    Session session = new Session();
                    session.setId("cs_" + call.getArgument(0));
                    session.setUrl("https://checkout.example.com/" + call.getArgument(0));
                    return session;
                });
        when(signatureVerifier.verify(anyString(), anyString()))
                .thenAnswer(call -> ApiResource.GSON.fromJson(call.<String>getArgument(0), Event.class));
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

    @Test
    void everyPaidInvoiceOfARecurringGiftIsPostedOnceAndReceipted() throws Exception {
        String donor = "donor." + UUID.randomUUID() + "@example.com";
        UUID subscriptionId = createSubscription.execute(tenantId, PaymentPurpose.TITHE, 5_000L, "USD",
                "42", null, donor, null, UUID.randomUUID().toString()).getId();
        String january = "in_jan_" + subscriptionId;
        String february = "in_feb_" + subscriptionId;
        when(stripeClient.retrieveInvoiceCharge(anyString(), anyLong())).thenAnswer(call -> new StripeClient.InvoiceCharge(
                "pi_" + call.getArgument(0), new StripeClient.CapturedChargeAmounts(5_000L, 175L, 4_825L)));

        assertThat(invoicePaid(january, subscriptionId, 5_000L)).isEqualTo(200);
        assertThat(invoicePaid(january, subscriptionId, 5_000L)).isEqualTo(200);
        assertThat(invoicePaid(february, subscriptionId, 5_000L)).isEqualTo(200);
        assertThat(invoicePaid("in_free_" + subscriptionId, subscriptionId, 0L)).isEqualTo(200);

        awaitOutboxDrained();
        assertThat(payments.findByTenantId(tenantId)).hasSize(2).allSatisfy(payment -> {
            assertThat(payment.getStatus()).isEqualTo(PaymentStatus.CAPTURED);
            assertThat(payment.getPurpose()).isEqualTo(PaymentPurpose.TITHE);
            assertThat(payment.getMemberId()).isEqualTo(42L);
            assertThat(payment.getCapturedFeeAmountMinor()).isEqualTo(175L);
        });
        assertThat(balance("4100")).isEqualByComparingTo("100.00");
        assertThat(balance("1110")).isEqualByComparingTo("96.50");
        verify(emailService, times(2)).sendEmail(
                eq(donor), anyString(), eq(EmailTemplateName.PAYMENT_RECEIPT), any(), eq(tenantId));
    }

    @Test
    void refundsReduceTheIncomeOfTheOriginalPaymentOnce() {
        UUID paymentId = createPayment("donor." + UUID.randomUUID() + "@example.com");
        assertThat(chargeRefunded(paymentId, 3_000L)).as("Stripe should retry until the payment is captured").isEqualTo(500);
        capture(paymentId, "evt_captured");
        Instant yesterday = Instant.now().minus(Duration.ofDays(1));
        Instant tomorrow = Instant.now().plus(Duration.ofDays(1));

        assertThat(chargeRefunded(paymentId, 3_000L)).isEqualTo(200);
        assertThat(chargeRefunded(paymentId, 3_000L)).isEqualTo(200);
        awaitOutboxDrained();
        assertThat(payments.findById(paymentId).orElseThrow().getStatus()).isEqualTo(PaymentStatus.CAPTURED);
        assertThat(balance("4200")).isEqualByComparingTo("70.00");
        assertThat(balance("1110")).isEqualByComparingTo("66.80");
        assertThat(payments.sumCapturedAmountByTenantAndCapturedAtBetween(tenantId, yesterday, tomorrow)).isEqualTo(7_000L);
        assertThat(payments.totalCapturedByFund(tenantId).get(0).get("total")).isEqualTo(7_000L);

        assertThat(chargeRefunded(paymentId, 10_000L)).isEqualTo(200);
        assertThat(chargeRefunded(paymentId, 3_000L)).as("an older event arriving late").isEqualTo(200);
        awaitOutboxDrained();
        assertThat(payments.findById(paymentId).orElseThrow().getStatus()).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(balance("4200")).isEqualByComparingTo("0.00");
        // Stripe keeps its fee when a payment is refunded.
        assertThat(balance("1110")).isEqualByComparingTo("-3.20");
        assertThat(payments.sumCapturedAmountByTenantAndCapturedAtBetween(tenantId, yesterday, tomorrow)).isZero();
    }

    private int invoicePaid(String invoiceId, UUID subscriptionId, long amountPaid) {
        return send("invoice.paid", """
                {"id":"%s","object":"invoice","amount_paid":%d,"currency":"usd","parent":{"type":"subscription_details",
                "subscription_details":{"subscription":"sub_1","metadata":{"subscriptionId":"%s"}}}}
                """.formatted(invoiceId, amountPaid, subscriptionId));
    }

    private int chargeRefunded(UUID paymentId, long totalRefunded) {
        return send("charge.refunded", """
                {"id":"ch_1","object":"charge","amount":10000,"amount_refunded":%d,"refunded":%s,"currency":"usd",
                "payment_intent":"pi_%s","metadata":{"paymentId":"%s"}}
                """.formatted(totalRefunded, totalRefunded == 10_000L, paymentId, paymentId));
    }

    private int send(String type, String object) {
        return webhookEndpoint.handle("signature", """
                {"id":"evt_%s","object":"event","type":"%s","api_version":"%s","created":%d,"data":{"object":%s}}
                """.formatted(UUID.randomUUID(), type, Stripe.API_VERSION, Instant.now().getEpochSecond(), object))
                .getStatusCode().value();
    }

    private BigDecimal balance(String accountCode) {
        return jdbc.queryForObject("select balance from accounting_accounts where tenant_id = ? and code = ?",
                BigDecimal.class, tenantId, accountCode);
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
