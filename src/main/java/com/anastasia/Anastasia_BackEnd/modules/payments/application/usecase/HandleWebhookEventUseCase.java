package com.anastasia.Anastasia_BackEnd.modules.payments.application.usecase;

import com.anastasia.Anastasia_BackEnd.common.i18n.LocalizedMessageService;
import com.anastasia.Anastasia_BackEnd.modules.payments.domain.events.PaymentEventType;
import com.anastasia.Anastasia_BackEnd.modules.payments.domain.model.PaymentIntent;
import com.anastasia.Anastasia_BackEnd.core.outbox.OutboxPublisher;
import com.anastasia.Anastasia_BackEnd.modules.payments.repository.PaymentIntentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Use case for handling webhook events from payment providers.
 * Processes authorized and captured events for payment intents.
 * Validates the payment intent and provider reference.
 * Updates the payment intent status and saves it to the repository.
 * Publishes relevant events to the outbox for further processing.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class HandleWebhookEventUseCase {

    private final PaymentIntentRepository paymentRepo;
    private final OutboxPublisher outbox;
    private final LocalizedMessageService messageService;

    @Transactional
    public void handleAuthorized(UUID paymentId,
                                 String providerRef,
                                 String providerEventId,
                                 String providerEventType,
                                 Instant occurredAt,
                                 Long amountMinor) {
        var pi = paymentRepo.findById(paymentId)
                .orElseThrow(() -> new IllegalArgumentException(messageService.get(
                        "payments.intent.unknown",
                        "Unknown payment intent: {0}",
                        paymentId
                )));

        enforceStripeProvider(pi, providerRef);
        pi.recordProviderEvent(providerEventId, providerEventType, occurredAt);
        pi.markAuthorized(providerRef, occurredAt, amountMinor);
        paymentRepo.save(pi);

        Map<String, Object> payload = new HashMap<>();
        payload.put("paymentId", pi.getId().toString());
        payload.put("providerRef", providerRef);
        payload.put("status", pi.getStatus().name());
        payload.put("authorizedAt", pi.getAuthorizedAt() != null ? pi.getAuthorizedAt().toString() : null);
        payload.put("authorizedAmountMinor", pi.getAuthorizedAmountMinor());
        payload.put("providerEventId", pi.getLastProviderEventId());
        payload.put("providerEventType", pi.getLastProviderEventType());
        payload.put("tenantId", pi.getTenantId() != null ? pi.getTenantId().toString() : null);
        payload.put("memberId", pi.getMemberId());
        payload.put("userId", pi.getUserId() != null ? pi.getUserId().toString() : null);
        payload.put("userEmail", pi.getUserEmail());

        outbox.publish(
                PaymentEventType.PAYMENT_AUTHORIZED,
                pi.getTenantId(),
                pi.getId().toString(),
                payload
        );
    }

    @Transactional
    public void handleCaptured(UUID paymentId,
                               String providerRef,
                               long gross,
                               long fees,
                               long net,
                               String currency,
                               String providerEventId,
                               String providerEventType,
                               Instant occurredAt) {
        var pi = paymentRepo.findById(paymentId)
                .orElseThrow(() -> new IllegalArgumentException(messageService.get(
                        "payments.intent.unknown",
                        "Unknown payment intent: {0}",
                        paymentId
                )));

        enforceStripeProvider(pi, providerRef);
        pi.recordProviderEvent(providerEventId, providerEventType, occurredAt);
        boolean alreadyCaptured = pi.getCapturedAt() != null;
        pi.markCaptured(providerRef, gross, fees, net, currency, occurredAt);
        paymentRepo.save(pi);
        if (alreadyCaptured) {
            log.info("Payment {} was already captured; ignoring repeated provider event {}", paymentId, providerEventId);
            return;
        }

        Map<String, Object> payload = new HashMap<>();
        payload.put("paymentId", pi.getId().toString());
        payload.put("providerRef", providerRef);
        payload.put("gross", gross);
        payload.put("fees", fees);
        payload.put("net", net);
        payload.put("currency", currency != null ? currency : (pi.getAmount() != null ? pi.getAmount().getCurrency() : null));
        // The receipt shows what the donor paid; the amounts above are in the currency of the Stripe account.
        payload.put("paidAmount", pi.getAmount().getAmount());
        payload.put("paidCurrency", pi.getAmount().getCurrency());
        payload.put("status", pi.getStatus().name());
        payload.put("tenantId", pi.getTenantId() != null ? pi.getTenantId().toString() : null);
        payload.put("purpose", pi.getPurpose() != null ? pi.getPurpose().name() : null);
        payload.put("fundId", pi.getFundId());
        payload.put("memberId", pi.getMemberId());
        payload.put("capturedAt", pi.getCapturedAt() != null ? pi.getCapturedAt().toString() : Instant.now().toString());
        payload.put("providerEventId", pi.getLastProviderEventId());
        payload.put("providerEventType", pi.getLastProviderEventType());
        payload.put("userId", pi.getUserId() != null ? pi.getUserId().toString() : null);
        payload.put("userEmail", pi.getUserEmail());

        outbox.publish(
                PaymentEventType.PAYMENT_CAPTURED,
                pi.getTenantId(),
                pi.getId().toString(),
                payload
        );
    }

    private void enforceStripeProvider(PaymentIntent pi, String providerRef) {
        if (!"STRIPE".equalsIgnoreCase(pi.getProvider())) {
            throw new IllegalStateException(messageService.get(
                    "payments.provider.unsupportedWebhook",
                    "Unsupported payment provider for webhook intent {0}",
                    pi.getId()
            ));
        }
        if (providerRef == null || providerRef.isBlank()) {
            throw new IllegalArgumentException(messageService.get(
                    "payments.providerRef.missing",
                    "providerRef missing for payment {0}",
                    pi.getId()
            ));
        }
        String currentRef = pi.getProviderRef();
        if (currentRef != null && !currentRef.equals(providerRef)) {
            log.error("Provider reference mismatch for payment {} (expected={}, received={})",
                    pi.getId(), currentRef, providerRef);
            throw new IllegalStateException(messageService.get(
                    "payments.providerRef.mismatch",
                    "Provider reference mismatch for payment {0}",
                    pi.getId()
            ));
        }
    }
}
