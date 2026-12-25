package com.anastasia.Anastasia_BackEnd.modules.payments.web.controller;

import com.anastasia.Anastasia_BackEnd.modules.payments.application.usecase.RecordPaymentReversalsUseCase;
import com.anastasia.Anastasia_BackEnd.modules.payments.application.usecase.HandleSubscriptionWebhookUseCase;
import com.anastasia.Anastasia_BackEnd.modules.payments.application.usecase.HandleWebhookEventUseCase;
import com.anastasia.Anastasia_BackEnd.modules.payments.application.usecase.RecordRecurringGiftUseCase;
import com.anastasia.Anastasia_BackEnd.modules.payments.stripe.StripeClient;
import com.anastasia.Anastasia_BackEnd.modules.registration.service.onboarding.OnboardingStripeWebhookService;
import com.anastasia.Anastasia_BackEnd.modules.registration.service.onboarding.TenantSubscriptionStripeWebhookService;
import com.anastasia.Anastasia_BackEnd.modules.payments.stripe.StripeWebhookVerifier;
import com.stripe.exception.StripeException;
import com.stripe.model.Charge;
import com.stripe.model.Dispute;
import com.stripe.model.Event;
import com.stripe.model.Invoice;
import com.stripe.model.PaymentIntent;
import com.stripe.model.Refund;
import com.stripe.model.StripeObject;
import com.stripe.model.Subscription;
import com.stripe.model.checkout.Session;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/webhooks/stripe")
@RequiredArgsConstructor
@Slf4j
public class WebhookController {

    private final StripeWebhookVerifier verifier;
    private final HandleWebhookEventUseCase paymentHandler;
    private final HandleSubscriptionWebhookUseCase subscriptionHandler;
    private final RecordRecurringGiftUseCase recurringGiftRecorder;
    private final RecordPaymentReversalsUseCase reversalRecorder;
    private final OnboardingStripeWebhookService onboardingStripeWebhookService;
    private final TenantSubscriptionStripeWebhookService tenantSubscriptionStripeWebhookService;
    private final StripeClient stripeClient;

    @PostMapping
    public ResponseEntity<Void> handle(@RequestHeader("Stripe-Signature") String sigHeader,
                                       @RequestBody String payload) {
        try {
            log.info("Stripe webhook received: payloadSize={}, signaturePresent={}",
                    payload != null ? payload.length() : 0,
                    sigHeader != null && !sigHeader.isBlank());
            Event event = verifier.verify(payload, sigHeader);
            log.info("Stripe webhook verified: id={}, type={}", event.getId(), event.getType());

            switch (event.getType()) {
                case "checkout.session.completed" -> handleCheckoutCompleted(event, payload, sigHeader);
                case "payment_intent.succeeded" -> handlePaymentSucceeded(event);
                case "charge.refunded" -> handleChargeRefunded(event);
                case "refund.updated", "refund.failed" -> handleRefundChanged(event);
                case "charge.dispute.funds_withdrawn", "charge.dispute.funds_reinstated" -> handleDisputeFundsMoved(event);
                case "customer.subscription.created" -> handleSubscriptionCreated(event, payload, sigHeader);
                case "customer.subscription.deleted" -> handleSubscriptionCanceled(event, payload, sigHeader);
                case "customer.subscription.updated" -> handleSubscriptionUpdated(event, payload, sigHeader);
                case "invoice.paid" -> handleInvoicePaid(event, payload, sigHeader);
                default -> log.debug("Ignoring unsupported Stripe event {}", event.getType());
            }
            log.info("Stripe webhook processed: id={}, type={}", event.getId(), event.getType());
            return ResponseEntity.ok().build();
        } catch (StripeException | IllegalArgumentException e) {
            log.warn("Invalid Stripe webhook: {}", e.getMessage());
            return ResponseEntity.badRequest().build();
        } catch (Exception e) {
            log.error("Stripe webhook handling failed", e);
            return ResponseEntity.internalServerError().build();
        }
    }

    // checkout was successful (but not captured yet)
    private void handleCheckoutCompleted(Event event, String payload, String sigHeader) {
        Session session = deserializeStripeObject(event, Session.class, "checkout.session.completed");
        if (session == null) {
            return;
        }
        {
            Instant occurredAt = event.getCreated() != null ? Instant.ofEpochSecond(event.getCreated()) : Instant.now();
            if (onboardingStripeWebhookService.handleCheckoutSessionCompleted(
                    event.getId(), event.getType(), occurredAt, payload, sigHeader, session)) {
                return;
            }
            if (tenantSubscriptionStripeWebhookService.handleCheckoutSessionCompleted(
                    event.getId(), occurredAt, payload, sigHeader, session)) {
                return;
            }
            Map<String, String> metadata = session.getMetadata();
            if (metadata == null) {
                log.warn("Checkout session missing metadata: {}", session.getId());
                return;
            }

            if ("subscription".equalsIgnoreCase(session.getMode())) {
                String subscriptionId = metadata.get("subscriptionId");
                if (subscriptionId == null) {
                    log.warn("Subscription checkout missing subscriptionId metadata: {}", session.getId());
                    return;
                }
                if (session.getSubscription() != null) {
                    subscriptionHandler.handleSubscriptionActivated(
                            UUID.fromString(subscriptionId),
                            session.getSubscription(),
                            event.getId(),
                            event.getType(),
                            occurredAt);
                } else {
                    log.debug("Subscription checkout completed without subscription id yet; awaiting subscription.created event");
                }
                return;
            }

            String paymentId = metadata.get("paymentId");
            if (paymentId == null) {
                log.warn("Checkout session missing paymentId metadata: {}", session.getId());
                return;
            }
            if (session.getPaymentIntent() == null) {
                log.warn("Checkout session missing payment intent id: {}", session.getId());
                return;
            }

            Long amountMinor = session.getAmountTotal();
            paymentHandler.handleAuthorized(
                    UUID.fromString(paymentId),
                    session.getPaymentIntent(),
                    event.getId(),
                    event.getType(),
                    event.getCreated() != null ? Instant.ofEpochSecond(event.getCreated()) : Instant.now(),
                    amountMinor
            );
        }
    }

    // means the payment has been captured (money transferred)
    private void handlePaymentSucceeded(Event event) {
        PaymentIntent paymentIntent = deserializeStripeObject(event, PaymentIntent.class, "payment_intent.succeeded");
        if (paymentIntent == null) {
            return;
        }
        {
            Map<String, String> metadata = paymentIntent.getMetadata();
            if (metadata == null || !metadata.containsKey("paymentId")) {
                log.warn("PaymentIntent succeeded event missing paymentId metadata: {}", paymentIntent.getId());
                return;
            }

            String paymentId = metadata.get("paymentId");
            long gross = paymentIntent.getAmountReceived() != null
                    ? paymentIntent.getAmountReceived()
                    : paymentIntent.getAmount();

            StripeClient.CapturedChargeAmounts amounts = resolveCapturedChargeAmounts(paymentIntent, gross);
            paymentHandler.handleCaptured(
                    UUID.fromString(paymentId),
                    paymentIntent.getId(),
                    amounts.grossAmountMinor(),
                    amounts.feeAmountMinor(),
                    amounts.netAmountMinor(),
                    amounts.currency(),
                    event.getId(),
                    event.getType(),
                    event.getCreated() != null ? Instant.ofEpochSecond(event.getCreated()) : Instant.now()
            );
        }
    }

    private StripeClient.CapturedChargeAmounts resolveCapturedChargeAmounts(PaymentIntent paymentIntent, long fallbackGross) {
        try {
            return stripeClient.retrieveCapturedChargeAmounts(paymentIntent, fallbackGross);
        } catch (StripeException | IllegalStateException ex) {
            log.warn("Unable to retrieve Stripe balance transaction fees for paymentIntent={}: {}",
                    paymentIntent.getId(), ex.getMessage());
            return StripeClient.CapturedChargeAmounts.withoutFees(fallbackGross, paymentIntent.getCurrency());
        }
    }

    private void handleSubscriptionCreated(Event event, String payload, String sigHeader) {
        Subscription subscription = deserializeStripeObject(event, Subscription.class, "customer.subscription.created");
        if (subscription == null) {
            return;
        }
        {
            Instant occurredAt = event.getCreated() != null ? Instant.ofEpochSecond(event.getCreated()) : Instant.now();
            if (onboardingStripeWebhookService.handleSubscriptionEvent(
                    event.getId(), event.getType(), occurredAt, payload, sigHeader, subscription)) {
                return;
            }
            if (tenantSubscriptionStripeWebhookService.handleSubscriptionUpdated(
                    event.getId(), occurredAt, payload, sigHeader, subscription)) {
                return;
            }
            Map<String, String> metadata = subscription.getMetadata();
            if (metadata == null || !metadata.containsKey("subscriptionId")) {
                log.warn("Subscription created event missing subscriptionId metadata: {}", subscription.getId());
                return;
            }
            subscriptionHandler.handleSubscriptionActivated(
                    UUID.fromString(metadata.get("subscriptionId")),
                    subscription.getId(),
                    event.getId(),
                    event.getType(),
                    occurredAt);
        }
    }

    private void handleSubscriptionCanceled(Event event, String payload, String sigHeader) {
        Subscription subscription = deserializeStripeObject(event, Subscription.class, "customer.subscription.deleted");
        if (subscription == null) {
            return;
        }
        {
            Instant occurredAt = event.getCreated() != null ? Instant.ofEpochSecond(event.getCreated()) : Instant.now();
            if (onboardingStripeWebhookService.handleSubscriptionEvent(
                    event.getId(), event.getType(), occurredAt, payload, sigHeader, subscription)) {
                return;
            }
            if (tenantSubscriptionStripeWebhookService.handleSubscriptionUpdated(event.getId(), occurredAt, payload, sigHeader, subscription)) {
                return;
            }
            Map<String, String> metadata = subscription.getMetadata();
            if (metadata == null || !metadata.containsKey("subscriptionId")) {
                log.warn("Subscription canceled event missing subscriptionId metadata: {}", subscription.getId());
                return;
            }
            subscriptionHandler.handleSubscriptionCanceled(
                    UUID.fromString(metadata.get("subscriptionId")),
                    event.getId(),
                    event.getType(),
                    occurredAt);
        }
    }

    private void handleSubscriptionUpdated(Event event, String payload, String sigHeader) {
        Subscription subscription = deserializeStripeObject(event, Subscription.class, "customer.subscription.updated");
        if (subscription == null) {
            return;
        }
        {
            Instant occurredAt = event.getCreated() != null ? Instant.ofEpochSecond(event.getCreated()) : Instant.now();
            if (onboardingStripeWebhookService.handleSubscriptionEvent(
                    event.getId(), event.getType(), occurredAt, payload, sigHeader, subscription)) {
                return;
            }
            if (tenantSubscriptionStripeWebhookService.handleSubscriptionUpdated(event.getId(), occurredAt, payload, sigHeader, subscription)) {
                return;
            }
            if ("canceled".equalsIgnoreCase(subscription.getStatus())) {
                Map<String, String> metadata = subscription.getMetadata();
                if (metadata != null && metadata.containsKey("subscriptionId")) {
                    subscriptionHandler.handleSubscriptionCanceled(
                            UUID.fromString(metadata.get("subscriptionId")),
                            event.getId(),
                            event.getType(),
                            occurredAt);
                }
            }
        }
    }

    private void handleInvoicePaid(Event event, String payload, String sigHeader) {
        Invoice invoice = deserializeStripeObject(event, Invoice.class, "invoice.paid");
        if (invoice == null) {
            return;
        }
        {
            Instant occurredAt = event.getCreated() != null ? Instant.ofEpochSecond(event.getCreated()) : Instant.now();
            // Only a recurring gift carries this metadata; the other subscriptions are what a church pays for the app.
            String giftSubscriptionId = subscriptionMetadata(invoice).get("subscriptionId");
            if (giftSubscriptionId != null) {
                recurringGiftRecorder.handleInvoicePaid(
                        UUID.fromString(giftSubscriptionId), invoice, event.getId(), event.getType(), occurredAt);
                return;
            }
            if (onboardingStripeWebhookService.handleInvoicePaid(event.getId(), event.getType(), occurredAt, payload, sigHeader, invoice)) {
                return;
            }
            tenantSubscriptionStripeWebhookService.handleInvoicePaid(event.getId(), occurredAt, payload, sigHeader, invoice);
        }
    }

    private Map<String, String> subscriptionMetadata(Invoice invoice) {
        if (invoice.getParent() == null || invoice.getParent().getSubscriptionDetails() == null
                || invoice.getParent().getSubscriptionDetails().getMetadata() == null) {
            return Map.of();
        }
        return invoice.getParent().getSubscriptionDetails().getMetadata();
    }

    private void handleChargeRefunded(Event event) {
        Charge charge = deserializeStripeObject(event, Charge.class, "charge.refunded");
        if (charge == null) {
            return;
        }
        boolean ours = charge.getMetadata() != null && charge.getMetadata().containsKey("paymentId");
        syncReversals(event, charge.getPaymentIntent(), ours);
    }

    private void handleRefundChanged(Event event) {
        Refund refund = deserializeStripeObject(event, Refund.class, event.getType());
        if (refund != null) {
            syncReversals(event, refund.getPaymentIntent(), false);
        }
    }

    private void handleDisputeFundsMoved(Event event) {
        Dispute dispute = deserializeStripeObject(event, Dispute.class, event.getType());
        if (dispute != null) {
            syncReversals(event, dispute.getPaymentIntent(), false);
        }
    }

    private void syncReversals(Event event, String paymentIntentId, boolean ours) {
        reversalRecorder.syncWithStripe(paymentIntentId, ours, event.getId(), event.getType(),
                event.getCreated() != null ? Instant.ofEpochSecond(event.getCreated()) : Instant.now());
    }

    private <T extends StripeObject> T deserializeStripeObject(Event event, Class<T> type, String eventType) {
        return event.getDataObjectDeserializer().getObject()
                .filter(type::isInstance)
                .map(type::cast)
                .orElseGet(() -> {
                    try {
                        StripeObject unsafe = event.getDataObjectDeserializer().deserializeUnsafe();
                        if (type.isInstance(unsafe)) {
                            log.warn("Unsafe-deserialized Stripe event payload for type={}", eventType);
                            return type.cast(unsafe);
                        }
                    } catch (Exception ex) {
                        log.warn("Unsafe deserialization failed for Stripe event type={} : {}", eventType, ex.getMessage());
                    }
                    log.warn("Unable to deserialize Stripe payload for event type={}", eventType);
                    return null;
                });
    }
}
