package com.anastasia.Anastasia_BackEnd.modules.payments.application.usecase;

import com.anastasia.Anastasia_BackEnd.core.outbox.OutboxPublisher;
import com.anastasia.Anastasia_BackEnd.modules.payments.domain.events.PaymentEventType;
import com.anastasia.Anastasia_BackEnd.modules.payments.domain.model.PaymentIntent;
import com.anastasia.Anastasia_BackEnd.modules.payments.repository.PaymentIntentRepository;
import com.anastasia.Anastasia_BackEnd.modules.payments.stripe.StripeClient;
import com.stripe.exception.StripeException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Brings a payment in line with Stripe after a refund, a failed refund or a dispute.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class RecordPaymentReversalsUseCase {

    private final PaymentIntentRepository paymentRepo;
    private final OutboxPublisher outbox;
    private final StripeClient stripeClient;

    /**
     * @param ours whether the event itself says that the payment is a gift or fee paid to a church
     */
    @Transactional
    public void syncWithStripe(String paymentIntentId, boolean ours, String providerEventId,
                               String providerEventType, Instant occurredAt) {
        Optional<PaymentIntent> found = paymentIntentId == null
                ? Optional.empty()
                : paymentRepo.findByProviderPaymentReference(paymentIntentId);
        if (found.isEmpty() && !ours) {
            log.warn("Event {} is about a payment that is not recorded here; ignoring it", providerEventId);
            return;
        }
        // Failing the webhook makes Stripe send it again, after the capture has been recorded.
        PaymentIntent payment = found.filter(candidate -> candidate.getCapturedAt() != null)
                .orElseThrow(() -> new IllegalStateException(
                        "Event arrived before the capture of its payment: " + providerEventId));

        List<StripeClient.PaymentReversal> reversals = retrieveReversals(paymentIntentId);
        if (reversals.isEmpty()) {
            log.info("No money has moved for payment {} yet", payment.getId());
            return;
        }

        long returned = -reversals.stream().mapToLong(StripeClient.PaymentReversal::amountMinor).sum();
        long returnedAsPaid = -reversals.stream().mapToLong(StripeClient.PaymentReversal::paidAmountMinor).sum();
        payment.recordProviderEvent(providerEventId, providerEventType, occurredAt);
        payment.recordReturnedAmount(returned, reversals.get(0).currency(),
                returnedAsPaid >= payment.getAmount().getAmount(), occurredAt);
        paymentRepo.save(payment);

        for (StripeClient.PaymentReversal reversal : reversals) {
            // The ledger skips the ones it already has.
            outbox.publish(PaymentEventType.PAYMENT_REVERSED, payment.getTenantId(), payment.getId().toString(), Map.of(
                    "paymentId", payment.getId().toString(),
                    "tenantId", payment.getTenantId().toString(),
                    "reversalId", reversal.id(),
                    "amount", reversal.amountMinor(),
                    "fee", reversal.feeMinor(),
                    "currency", reversal.currency(),
                    "occurredAt", reversal.occurredAt().toString()));
        }
    }

    private List<StripeClient.PaymentReversal> retrieveReversals(String paymentIntentId) {
        try {
            return stripeClient.retrieveReversals(paymentIntentId);
        } catch (StripeException ex) {
            throw new IllegalStateException("Unable to look up the refunds and disputes of a payment", ex);
        }
    }
}
