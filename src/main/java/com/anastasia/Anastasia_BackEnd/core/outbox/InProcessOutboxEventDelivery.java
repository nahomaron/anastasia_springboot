package com.anastasia.Anastasia_BackEnd.core.outbox;

import com.anastasia.Anastasia_BackEnd.core.notification.listener.PaymentNotificationHandler;
import com.anastasia.Anastasia_BackEnd.modules.accounting.messaging.PaymentAccountingHandler;
import com.anastasia.Anastasia_BackEnd.modules.payments.domain.events.PaymentEventType;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Delivers outbox events inside this application, for environments that run without Kafka.
 */
@Component
@ConditionalOnProperty(name = "app.kafka.enabled", havingValue = "false")
@RequiredArgsConstructor
@Slf4j
public class InProcessOutboxEventDelivery implements OutboxEventDelivery {

    /**
     * Events piled up while nothing delivered them. The ledger still needs the old ones,
     * but nobody should get an email about a payment they made long ago.
     */
    private static final Duration MAX_AGE_FOR_EMAIL = Duration.ofDays(1);

    private final PaymentAccountingHandler accountingHandler;
    private final PaymentNotificationHandler notificationHandler;

    @Override
    public void deliver(Enum<?> eventType, OutboxEntity event) {
        if (!(eventType instanceof PaymentEventType paymentEventType)) {
            log.debug("No in-process consumer for outbox event type={}", eventType);
            return;
        }
        JsonNode payload = event.getPayload();
        if (paymentEventType == PaymentEventType.PAYMENT_CAPTURED) {
            accountingHandler.handlePaymentCaptured(event.getTenantId(), payload);
        } else if (paymentEventType == PaymentEventType.PAYMENT_REFUNDED) {
            accountingHandler.handlePaymentRefunded(event.getTenantId(), payload);
        }
        if (event.getCreatedAt().isBefore(Instant.now().minus(MAX_AGE_FOR_EMAIL))) {
            return;
        }
        switch (paymentEventType) {
            case PAYMENT_CAPTURED -> notificationHandler.handlePaymentCaptured(payload);
            case SUBSCRIPTION_ACTIVATED -> notificationHandler.handleSubscriptionActivated(payload);
            case SUBSCRIPTION_CANCELED -> notificationHandler.handleSubscriptionCanceled(payload);
            default -> log.debug("No in-process consumer for outbox event type={}", eventType);
        }
    }
}
