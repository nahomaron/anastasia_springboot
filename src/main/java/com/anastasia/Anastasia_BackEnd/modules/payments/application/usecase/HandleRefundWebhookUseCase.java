package com.anastasia.Anastasia_BackEnd.modules.payments.application.usecase;

import com.anastasia.Anastasia_BackEnd.core.outbox.OutboxPublisher;
import com.anastasia.Anastasia_BackEnd.modules.payments.domain.events.PaymentEventType;
import com.anastasia.Anastasia_BackEnd.modules.payments.domain.model.PaymentIntent;
import com.anastasia.Anastasia_BackEnd.modules.payments.repository.PaymentIntentRepository;
import com.stripe.model.Charge;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Records money returned to a donor. Stripe reports the total refunded so far, so only the increase is new.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class HandleRefundWebhookUseCase {

    private final PaymentIntentRepository paymentRepo;
    private final OutboxPublisher outbox;

    @Transactional
    public void handleRefunded(Charge charge, String providerEventId, String providerEventType, Instant occurredAt) {
        Optional<PaymentIntent> found = charge.getPaymentIntent() == null
                ? Optional.empty()
                : paymentRepo.findByProviderPaymentReference(charge.getPaymentIntent());
        if (found.isEmpty() && (charge.getMetadata() == null || !charge.getMetadata().containsKey("paymentId"))) {
            log.warn("Refunded charge {} does not belong to a recorded payment; ignoring it", charge.getId());
            return;
        }
        // Failing the webhook makes Stripe send it again, after the capture has been recorded.
        PaymentIntent payment = found.filter(candidate -> candidate.getCapturedAt() != null)
                .orElseThrow(() -> new IllegalStateException(
                        "Refund arrived before the capture of its payment: charge " + charge.getId()));

        long alreadyRefunded = payment.getRefundedAmountMinor() != null ? payment.getRefundedAmountMinor() : 0L;
        long totalRefunded = charge.getAmountRefunded() != null ? charge.getAmountRefunded() : 0L;
        if (totalRefunded <= alreadyRefunded) {
            log.info("Refund of payment {} is already recorded; ignoring event {}", payment.getId(), providerEventId);
            return;
        }

        payment.recordProviderEvent(providerEventId, providerEventType, occurredAt);
        payment.recordRefund(totalRefunded, charge.getCurrency(), Boolean.TRUE.equals(charge.getRefunded()), occurredAt);
        paymentRepo.save(payment);

        Map<String, Object> payload = new HashMap<>();
        payload.put("paymentId", payment.getId().toString());
        payload.put("tenantId", payment.getTenantId().toString());
        payload.put("amount", totalRefunded - alreadyRefunded);
        payload.put("totalRefunded", totalRefunded);
        payload.put("currency", charge.getCurrency());
        payload.put("status", payment.getStatus().name());
        payload.put("refundedAt", payment.getRefundedAt().toString());

        outbox.publish(PaymentEventType.PAYMENT_REFUNDED, payment.getTenantId(), payment.getId().toString(), payload);
    }
}
