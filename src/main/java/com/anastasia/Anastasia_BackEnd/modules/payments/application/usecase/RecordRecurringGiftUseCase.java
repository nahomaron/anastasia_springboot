package com.anastasia.Anastasia_BackEnd.modules.payments.application.usecase;

import com.anastasia.Anastasia_BackEnd.modules.payments.domain.model.PaymentIntent;
import com.anastasia.Anastasia_BackEnd.modules.payments.domain.model.PaymentSubscription;
import com.anastasia.Anastasia_BackEnd.modules.payments.repository.PaymentIntentRepository;
import com.anastasia.Anastasia_BackEnd.modules.payments.repository.PaymentSubscriptionRepository;
import com.anastasia.Anastasia_BackEnd.modules.payments.stripe.StripeClient;
import com.stripe.exception.StripeException;
import com.stripe.model.Invoice;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/**
 * Turns each paid invoice of a recurring gift into a captured payment of its own,
 * so that it reaches the ledger, the totals and the donor's receipts like a one-time gift.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class RecordRecurringGiftUseCase {

    private final PaymentSubscriptionRepository subscriptionRepo;
    private final PaymentIntentRepository paymentRepo;
    private final HandleWebhookEventUseCase paymentHandler;
    private final StripeClient stripeClient;

    @Transactional
    public void handleInvoicePaid(UUID subscriptionId, Invoice invoice, String providerEventId,
                                  String providerEventType, Instant occurredAt) {
        long amountPaid = invoice.getAmountPaid() != null ? invoice.getAmountPaid() : 0L;
        if (amountPaid <= 0) {
            log.info("Invoice {} of subscription {} took no money; nothing to record", invoice.getId(), subscriptionId);
            return;
        }
        PaymentSubscription subscription = subscriptionRepo.findById(subscriptionId)
                .orElseThrow(() -> new IllegalArgumentException("Unknown payment subscription: " + subscriptionId));
        String idempotencyKey = "stripe-invoice:" + invoice.getId();
        if (paymentRepo.findByTenantIdAndIdempotencyKey(subscription.getTenantId(), idempotencyKey).isPresent()) {
            log.info("Invoice {} is already recorded; ignoring repeated event {}", invoice.getId(), providerEventId);
            return;
        }

        StripeClient.InvoiceCharge charge = retrieveCharge(invoice, amountPaid);
        PaymentIntent payment = PaymentIntent.newInitiated(
                subscription.getTenantId(),
                subscription.getPurpose(),
                amountPaid,
                invoice.getCurrency(),
                parseMemberId(subscription),
                subscription.getUserId(),
                subscription.getUserEmail(),
                subscription.getFundId(),
                idempotencyKey);
        payment.setProvider("STRIPE");
        paymentRepo.save(payment);

        paymentHandler.handleCaptured(
                payment.getId(),
                charge.providerReference(),
                charge.amounts().grossAmountMinor(),
                charge.amounts().feeAmountMinor(),
                charge.amounts().netAmountMinor(),
                charge.amounts().currency(),
                providerEventId,
                providerEventType,
                occurredAt);
    }

    private StripeClient.InvoiceCharge retrieveCharge(Invoice invoice, long amountPaid) {
        try {
            return stripeClient.retrieveInvoiceCharge(invoice.getId(), amountPaid, invoice.getCurrency());
        } catch (StripeException ex) {
            // Failing the webhook makes Stripe send it again later.
            throw new IllegalStateException("Unable to look up the charge of invoice " + invoice.getId(), ex);
        }
    }

    private Long parseMemberId(PaymentSubscription subscription) {
        String memberId = subscription.getMemberId();
        if (memberId == null || memberId.isBlank()) {
            return null;
        }
        try {
            return Long.valueOf(memberId.trim());
        } catch (NumberFormatException ex) {
            log.warn("Subscription {} has a member ID that is not a number", subscription.getId());
            return null;
        }
    }
}
