package com.anastasia.Anastasia_BackEnd.modules.payments.stripe;

import com.stripe.exception.StripeException;
import com.stripe.model.BalanceTransaction;
import com.stripe.model.Charge;
import com.stripe.model.Dispute;
import com.stripe.model.InvoicePayment;
import com.stripe.model.PaymentIntent;
import com.stripe.model.Refund;
import com.stripe.model.Subscription;
import com.stripe.model.checkout.Session;
import com.stripe.net.RequestOptions;
import com.stripe.param.DisputeListParams;
import com.stripe.param.InvoicePaymentListParams;
import com.stripe.param.RefundListParams;
import com.stripe.param.checkout.SessionCreateParams;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Client for interacting with the Stripe API to create checkout sessions.
 * Provides methods for creating one-time payment sessions and subscription sessions.
 * Uses configuration properties for success and cancel URLs.
 * Handles idempotency to prevent duplicate session creation.
 * Returns the created Stripe Session object.
 */
@Component
@RequiredArgsConstructor
public class StripeClient {
    private final Environment environment;

    @Value("${stripe.success-url:}") private String successUrlTemplate;
    @Value("${stripe.cancel-url:}")  private String cancelUrlTemplate;

    public Session createCheckoutSession(String paymentId,
                                         UUID tenantId,
                                         long amountMinor,
                                         String currency,
                                         String purposeLabel,
                                         String idempotencyKey) throws StripeException {

        String successUrl = successUrlTemplate.replace("{PAYMENT_ID}", paymentId);
        String cancelUrl  = cancelUrlTemplate.replace("{PAYMENT_ID}", paymentId);
        String normalizedCurrency = currency.toLowerCase(Locale.ROOT);
        String tenant = tenantId.toString();

        // Metadata for the PaymentIntent
        var paymentIntentData = SessionCreateParams.PaymentIntentData.builder()
                .putMetadata("paymentId", paymentId)
                .putMetadata("tenantId", tenant)
                .putMetadata("purpose", purposeLabel)
                .build();

        // Create the checkout session parameters
        var params = SessionCreateParams.builder()
                .setMode(SessionCreateParams.Mode.PAYMENT)
                .setClientReferenceId(paymentId)
                .setSuccessUrl(successUrl)
                .setCancelUrl(cancelUrl)
                .putMetadata("paymentId", paymentId)
                .putMetadata("tenantId", tenant)
                .addLineItem(SessionCreateParams.LineItem.builder()
                        .setQuantity(1L)
                        .setPriceData(SessionCreateParams.LineItem.PriceData.builder()
                                .setCurrency(normalizedCurrency)
                                .setUnitAmount(amountMinor)
                                .setProductData(SessionCreateParams.LineItem.PriceData.ProductData.builder()
                                        .setName("Anastasia: " + purposeLabel)
                                        .build())
                                .build())
                        .build())
                .setPaymentIntentData(paymentIntentData)
                .build();

        var options = buildRequestOptions("checkout:" + tenant + ":" + idempotencyKey);

        return Session.create(params, options);
    }

    public Session createSubscriptionCheckoutSession(String subscriptionId,
                                                     UUID tenantId,
                                                     long amountMinor,
                                                     String currency,
                                                     String purposeLabel,
                                                     String idempotencyKey) throws StripeException {

        String successUrl = successUrlTemplate.replace("{PAYMENT_ID}", subscriptionId);
        String cancelUrl  = cancelUrlTemplate.replace("{PAYMENT_ID}", subscriptionId);
        String normalizedCurrency = currency.toLowerCase(Locale.ROOT);
        String tenant = tenantId.toString();

        var recurring = SessionCreateParams.LineItem.PriceData.Recurring.builder()
                .setInterval(SessionCreateParams.LineItem.PriceData.Recurring.Interval.MONTH)
                .build();

        var priceData = SessionCreateParams.LineItem.PriceData.builder()
                .setCurrency(normalizedCurrency)
                .setUnitAmount(amountMinor)
                .setRecurring(recurring)
                .setProductData(SessionCreateParams.LineItem.PriceData.ProductData.builder()
                        .setName("Anastasia Subscription: " + purposeLabel)
                        .build())
                .build();

        var subscriptionData = SessionCreateParams.SubscriptionData.builder()
                .putMetadata("subscriptionId", subscriptionId)
                .putMetadata("tenantId", tenant)
                .putMetadata("purpose", purposeLabel)
                .build();

        var params = SessionCreateParams.builder()
                .setMode(SessionCreateParams.Mode.SUBSCRIPTION)
                .setClientReferenceId(subscriptionId)
                .setSuccessUrl(successUrl)
                .setCancelUrl(cancelUrl)
                .putMetadata("subscriptionId", subscriptionId)
                .putMetadata("tenantId", tenant)
                .addLineItem(SessionCreateParams.LineItem.builder()
                        .setQuantity(1L)
                        .setPriceData(priceData)
                        .build())
                .setSubscriptionData(subscriptionData)
                .build();

        var options = buildRequestOptions("subscription:" + tenant + ":" + idempotencyKey);

        return Session.create(params, options);
    }

    public Session createOnboardingSubscriptionCheckoutSession(String onboardingSessionId,
                                                               String ownerEmail,
                                                               String priceId,
                                                               String purposeLabel,
                                                               String idempotencyKey) throws StripeException {

        String successUrl = successUrlTemplate.replace("{PAYMENT_ID}", onboardingSessionId);
        String cancelUrl = cancelUrlTemplate.replace("{PAYMENT_ID}", onboardingSessionId);

        var subscriptionData = SessionCreateParams.SubscriptionData.builder()
                .putMetadata("onboardingSessionId", onboardingSessionId)
                .putMetadata("billingContext", "TENANT_ONBOARDING")
                .putMetadata("purpose", purposeLabel)
                .build();

        SessionCreateParams.Builder paramsBuilder = SessionCreateParams.builder()
                .setMode(SessionCreateParams.Mode.SUBSCRIPTION)
                .setClientReferenceId(onboardingSessionId)
                .setSuccessUrl(successUrl)
                .setCancelUrl(cancelUrl)
                .putMetadata("onboardingSessionId", onboardingSessionId)
                .putMetadata("billingContext", "TENANT_ONBOARDING")
                .addLineItem(SessionCreateParams.LineItem.builder()
                        .setQuantity(1L)
                        .setPrice(priceId)
                        .build())
                .setSubscriptionData(subscriptionData);

        if (ownerEmail != null && !ownerEmail.isBlank()) {
            paramsBuilder.setCustomerEmail(ownerEmail.trim());
        }

        var params = paramsBuilder.build();

        var options = buildRequestOptions(
                "onboarding-subscription:" + onboardingSessionId + ":" + idempotencyKey
        );

        return Session.create(params, options);
    }

    public Session createTenantUpgradeSubscriptionCheckoutSession(String upgradeRequestId,
                                                                  String providerCustomerId,
                                                                  String priceId,
                                                                  String purposeLabel,
                                                                  String idempotencyKey) throws StripeException {

        String successUrl = successUrlTemplate.replace("{PAYMENT_ID}", upgradeRequestId);
        String cancelUrl = cancelUrlTemplate.replace("{PAYMENT_ID}", upgradeRequestId);

        var subscriptionData = SessionCreateParams.SubscriptionData.builder()
                .putMetadata("upgradeRequestId", upgradeRequestId)
                .putMetadata("billingContext", "TENANT_SELF_SERVICE_UPGRADE")
                .putMetadata("purpose", purposeLabel)
                .build();

        SessionCreateParams.Builder paramsBuilder = SessionCreateParams.builder()
                .setMode(SessionCreateParams.Mode.SUBSCRIPTION)
                .setClientReferenceId(upgradeRequestId)
                .setSuccessUrl(successUrl)
                .setCancelUrl(cancelUrl)
                .putMetadata("upgradeRequestId", upgradeRequestId)
                .putMetadata("billingContext", "TENANT_SELF_SERVICE_UPGRADE")
                .addLineItem(SessionCreateParams.LineItem.builder()
                        .setQuantity(1L)
                        .setPrice(priceId)
                        .build())
                .setSubscriptionData(subscriptionData);

        if (providerCustomerId != null && !providerCustomerId.isBlank()) {
            paramsBuilder.setCustomer(providerCustomerId.trim());
        }

        var params = paramsBuilder.build();

        var options = buildRequestOptions(
                "tenant-upgrade-subscription:" + upgradeRequestId + ":" + idempotencyKey
        );

        return Session.create(params, options);
    }

    public Session retrieveCheckoutSession(String checkoutSessionId) throws StripeException {
        return Session.retrieve(checkoutSessionId, buildReadRequestOptions());
    }

    public Subscription retrieveSubscription(String subscriptionId) throws StripeException {
        return Subscription.retrieve(subscriptionId, buildReadRequestOptions());
    }

    /** Finds the charge behind a paid invoice, because the invoice itself does not say which payment settled it. */
    public InvoiceCharge retrieveInvoiceCharge(String invoiceId, long amountPaidMinor, String currency) throws StripeException {
        RequestOptions options = buildReadRequestOptions();
        var params = InvoicePaymentListParams.builder()
                .setInvoice(invoiceId)
                .setStatus(InvoicePaymentListParams.Status.PAID)
                .build();
        for (InvoicePayment invoicePayment : InvoicePayment.list(params, options).getData()) {
            String paymentIntentId = invoicePayment.getPayment() != null ? invoicePayment.getPayment().getPaymentIntent() : null;
            if (paymentIntentId != null) {
                PaymentIntent paymentIntent = PaymentIntent.retrieve(paymentIntentId, options);
                return new InvoiceCharge(paymentIntentId, retrieveCapturedChargeAmounts(paymentIntent, amountPaidMinor));
            }
        }
        // Paid outside Stripe and only marked as paid there.
        return new InvoiceCharge(invoiceId, CapturedChargeAmounts.withoutFees(amountPaidMinor, currency));
    }

    public record InvoiceCharge(String providerReference, CapturedChargeAmounts amounts) {
    }

    public CapturedChargeAmounts retrieveCapturedChargeAmounts(PaymentIntent paymentIntent, long fallbackGrossAmountMinor)
            throws StripeException {
        String latestChargeId = paymentIntent.getLatestCharge();
        if (latestChargeId == null || latestChargeId.isBlank()) {
            return CapturedChargeAmounts.withoutFees(fallbackGrossAmountMinor, paymentIntent.getCurrency());
        }

        RequestOptions options = buildReadRequestOptions();
        Charge charge = paymentIntent.getLatestChargeObject() != null
                ? paymentIntent.getLatestChargeObject()
                : Charge.retrieve(latestChargeId, options);

        BalanceTransaction balanceTransaction = charge.getBalanceTransactionObject();
        if (balanceTransaction == null && charge.getBalanceTransaction() != null && !charge.getBalanceTransaction().isBlank()) {
            balanceTransaction = BalanceTransaction.retrieve(charge.getBalanceTransaction(), options);
        }
        if (balanceTransaction == null) {
            return CapturedChargeAmounts.withoutFees(fallbackGrossAmountMinor, paymentIntent.getCurrency());
        }

        long gross = balanceTransaction.getAmount() != null ? balanceTransaction.getAmount() : fallbackGrossAmountMinor;
        long fees = balanceTransaction.getFee() != null ? balanceTransaction.getFee() : 0L;
        long net = balanceTransaction.getNet() != null ? balanceTransaction.getNet() : gross - fees;
        return new CapturedChargeAmounts(gross, fees, net, balanceTransaction.getCurrency());
    }

    /** Amounts are in the currency of the Stripe account, which can differ from what the donor paid in. */
    public record CapturedChargeAmounts(long grossAmountMinor, long feeAmountMinor, long netAmountMinor, String currency) {
        public static CapturedChargeAmounts withoutFees(long grossAmountMinor, String currency) {
            return new CapturedChargeAmounts(grossAmountMinor, 0L, grossAmountMinor, currency);
        }
    }

    /**
     * Lists every movement of money that followed the capture: refunds, refunds that failed and came back,
     * and disputes lost or won. Reading them all makes the order in which webhooks arrive irrelevant.
     */
    public List<PaymentReversal> retrieveReversals(String paymentIntentId) throws StripeException {
        RequestOptions options = buildReadRequestOptions();
        List<PaymentReversal> reversals = new ArrayList<>();
        var refunds = Refund.list(RefundListParams.builder()
                .setPaymentIntent(paymentIntentId)
                .addExpand("data.balance_transaction")
                .addExpand("data.failure_balance_transaction")
                .build(), options);
        for (Refund refund : refunds.autoPagingIterable()) {
            addReversal(reversals, refund.getBalanceTransactionObject(), refund.getAmount());
            addReversal(reversals, refund.getFailureBalanceTransactionObject(), refund.getAmount());
        }
        var disputes = Dispute.list(DisputeListParams.builder().setPaymentIntent(paymentIntentId).build(), options);
        for (Dispute dispute : disputes.autoPagingIterable()) {
            for (BalanceTransaction movement : dispute.getBalanceTransactions()) {
                addReversal(reversals, movement, dispute.getAmount());
            }
        }
        return reversals;
    }

    private void addReversal(List<PaymentReversal> reversals, BalanceTransaction movement, long paidAmountMinor) {
        if (movement == null) {
            return; // Still pending: no money has moved.
        }
        reversals.add(new PaymentReversal(
                movement.getId(),
                movement.getAmount(),
                movement.getFee() != null ? movement.getFee() : 0L,
                movement.getCurrency(),
                Long.signum(movement.getAmount()) * paidAmountMinor,
                Instant.ofEpochSecond(movement.getCreated())));
    }

    /**
     * Amounts are negative when money leaves the account. {@code paidAmountMinor} is the same movement
     * in the currency the donor paid in.
     */
    public record PaymentReversal(String id, long amountMinor, long feeMinor, String currency,
                                  long paidAmountMinor, Instant occurredAt) {
    }

    private RequestOptions buildRequestOptions(String idempotencyKey) {
        String apiKey = resolveApiKey();
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException(
                    "Stripe secret key missing: configure stripe.secret-key or STRIPE_SECRET_KEY"
            );
        }
        if (!apiKey.startsWith("sk_")) {
            throw new IllegalStateException("Invalid Stripe API key format for backend; expected key starting with 'sk_'.");
        }

        return RequestOptions.builder()
                .setApiKey(apiKey)
                .setIdempotencyKey(idempotencyKey)
                .build();
    }

    private RequestOptions buildReadRequestOptions() {
        String apiKey = resolveApiKey();
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException(
                    "Stripe secret key missing: configure stripe.secret-key or STRIPE_SECRET_KEY"
            );
        }
        if (!apiKey.startsWith("sk_")) {
            throw new IllegalStateException("Invalid Stripe API key format for backend; expected key starting with 'sk_'.");
        }
        return RequestOptions.builder()
                .setApiKey(apiKey)
                .build();
    }

    private String resolveApiKey() {
        String secretKey = environment.getProperty("stripe.secret-key");
        if (secretKey != null && !secretKey.isBlank()) {
            return secretKey.trim();
        }
        String apiKey = environment.getProperty("stripe.api-key");
        if (apiKey != null && !apiKey.isBlank()) {
            return apiKey.trim();
        }
        return null;
    }
}
