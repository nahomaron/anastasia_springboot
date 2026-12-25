package com.anastasia.Anastasia_BackEnd.modules.accounting.messaging;

import com.anastasia.Anastasia_BackEnd.common.i18n.LocalizedMessageService;
import com.anastasia.Anastasia_BackEnd.modules.accounting.dto.PaymentCapturedMessage;
import com.anastasia.Anastasia_BackEnd.modules.accounting.dto.PaymentReversedMessage;
import com.anastasia.Anastasia_BackEnd.modules.accounting.repository.AccountRepository;
import com.anastasia.Anastasia_BackEnd.modules.accounting.service.ChartOfAccountsService;
import com.anastasia.Anastasia_BackEnd.modules.accounting.service.TransactionService;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Records captured, refunded and disputed payments in the ledger, whichever way the event was delivered.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class PaymentAccountingHandler {

    private final TransactionService transactionService;
    private final ChartOfAccountsService chartOfAccountsService;
    private final AccountRepository accountRepository;
    private final LocalizedMessageService messageService;

    /**
     * Runs in its own transaction so that one payment that cannot be posted does not undo the others in a batch.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void handlePaymentCaptured(UUID eventTenantId, JsonNode payload) {
        PaymentCapturedMessage message = toMessage(eventTenantId, payload);
        if (accountRepository.findByTenantId(message.getTenantId()).isEmpty()) {
            // Churches can take payments before anyone opens the accounting screens.
            chartOfAccountsService.createInitialChartOfAccounts(message.getTenantId());
        }
        transactionService.recordPaymentCapture(message);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void handlePaymentReversed(UUID eventTenantId, JsonNode payload) {
        transactionService.recordPaymentReversal(PaymentReversedMessage.builder()
                .tenantId(resolveTenantId(eventTenantId, payload))
                .paymentId(getText(payload, "paymentId"))
                .reversalId(getText(payload, "reversalId"))
                .currency(getText(payload, "currency"))
                .amountMinor(getLong(payload, "amount"))
                .feeMinor(getLong(payload, "fee"))
                .occurredAt(parseInstant(getText(payload, "occurredAt")))
                .build());
    }

    private PaymentCapturedMessage toMessage(UUID eventTenantId, JsonNode payload) {
        UUID tenantId = resolveTenantId(eventTenantId, payload);
        if (tenantId == null) {
            throw new IllegalArgumentException(messageService.get(
                    "accounting.paymentCapture.tenantId.missing",
                    "Captured payment payload missing tenantId"
            ));
        }

        return PaymentCapturedMessage.builder()
                .tenantId(tenantId)
                .paymentId(getText(payload, "paymentId"))
                .providerRef(getText(payload, "providerRef"))
                .purpose(getText(payload, "purpose"))
                .currency(getText(payload, "currency"))
                .grossAmountMinor(getLong(payload, "gross"))
                .netAmountMinor(getLong(payload, "net"))
                .feeAmountMinor(getLong(payload, "fees"))
                .fundId(getText(payload, "fundId"))
                .memberId(getText(payload, "memberId"))
                .capturedAt(parseInstant(getText(payload, "capturedAt")))
                .build();
    }

    private UUID resolveTenantId(UUID eventTenantId, JsonNode payload) {
        String payloadTenant = getText(payload, "tenantId");
        return payloadTenant != null && !payloadTenant.isBlank() ? parseTenantId(payloadTenant) : eventTenantId;
    }

    private UUID parseTenantId(String raw) {
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException(messageService.get(
                    "accounting.tenantId.invalid",
                    "Invalid tenantId supplied for accounting event: {0}",
                    raw
            ), ex);
        }
    }

    private String getText(JsonNode node, String fieldName) {
        JsonNode child = node.get(fieldName);
        if (child == null || child.isNull()) {
            return null;
        }
        return child.asText();
    }

    private Long getLong(JsonNode node, String fieldName) {
        JsonNode child = node.get(fieldName);
        if (child == null || child.isNull()) {
            return null;
        }
        try {
            return child.isNumber() ? child.longValue() : Long.parseLong(child.asText());
        } catch (NumberFormatException ex) {
            log.warn("Unable to parse numeric field '{}' from payload: {}", fieldName, child.asText());
            return null;
        }
    }

    private Instant parseInstant(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Instant.parse(value);
        } catch (Exception ex) {
            log.warn("Unable to parse instant '{}'", value);
            return null;
        }
    }
}
