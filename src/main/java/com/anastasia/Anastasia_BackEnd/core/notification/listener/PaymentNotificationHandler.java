package com.anastasia.Anastasia_BackEnd.core.notification.listener;

import com.anastasia.Anastasia_BackEnd.core.notification.channel.EmailNotificationService;
import com.anastasia.Anastasia_BackEnd.core.notification.template.EmailTemplateName;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Emails the payer about payment events, whichever way the event was delivered.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class PaymentNotificationHandler {

    private final EmailNotificationService emailService;

    public void handlePaymentCaptured(JsonNode payload) {
        try {
            String email = payerEmail(payload);
            String paymentId = payload.path("paymentId").asText();
            long amount = payload.path("paidAmount").asLong(payload.path("gross").asLong());
            String currency = payload.path("paidCurrency").asText(payload.path("currency").asText());
            UUID tenantId = parseTenantId(payload);

            if (email == null || email.isBlank()) {
                log.warn("Missing email in payment.captured event for paymentId={}", safeValue(paymentId));
                return;
            }

            emailService.sendEmail(
                    email,
                    "Payment Confirmation",
                    EmailTemplateName.PAYMENT_RECEIPT,
                    Map.of(
                            "amount", amount / 100.0,
                            "currency", currency,
                            "paymentId", paymentId
                    ),
                    tenantId
            );

        } catch (Exception e) {
            log.error("Failed to handle payment.captured event", e);
        }
    }

    public void handleSubscriptionActivated(JsonNode payload) {
        try {
            String email = payerEmail(payload);
            String subId = payload.path("subscriptionId").asText();
            String purpose = payload.path("purpose").asText();
            UUID tenantId = parseTenantId(payload);

            if (email == null || email.isBlank()) {
                log.warn("Missing email in subscriptions.activated event for subscriptionId={}", safeValue(subId));
                return;
            }

            emailService.sendEmail(
                    email,
                    "Subscription Activated",
                    EmailTemplateName.SUBSCRIPTION_ACTIVATED,
                    Map.of("subscriptionId", subId, "purpose", purpose),
                    tenantId
            );

        } catch (Exception e) {
            log.error("Failed to handle subscriptions.activated event", e);
        }
    }

    public void handleSubscriptionCanceled(JsonNode payload) {
        try {
            String email = payerEmail(payload);
            String subId = payload.path("subscriptionId").asText();
            UUID tenantId = parseTenantId(payload);

            if (email == null || email.isBlank()) {
                log.warn("Missing email in subscriptions.canceled event for subscriptionId={}", safeValue(subId));
                return;
            }

            emailService.sendEmail(
                    email,
                    "Subscription Canceled",
                    EmailTemplateName.SUBSCRIPTION_CANCELED,
                    Map.of("subscriptionId", subId),
                    tenantId
            );

        } catch (Exception e) {
            log.error("Failed to handle subscriptions.canceled event", e);
        }
    }

    private String payerEmail(JsonNode payload) {
        String memberEmail = payload.path("memberEmail").asText(null);
        return memberEmail != null && !memberEmail.isBlank() ? memberEmail : payload.path("userEmail").asText(null);
    }

    private String safeValue(String value) {
        return value == null || value.isBlank() ? "unknown" : value;
    }

    private UUID parseTenantId(JsonNode payload) {
        String rawTenantId = payload.path("tenantId").asText(null);
        if (rawTenantId == null || rawTenantId.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(rawTenantId);
        } catch (IllegalArgumentException ex) {
            log.warn("Invalid tenantId on payment notification payload: {}", rawTenantId);
            return null;
        }
    }
}
