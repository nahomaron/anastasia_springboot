package com.anastasia.Anastasia_BackEnd.modules.accounting.dto;

import lombok.Builder;
import lombok.Value;

import java.time.Instant;
import java.util.UUID;

/**
 * One movement of money after a capture. The amount is negative when money left the account.
 */
@Value
@Builder
public class PaymentReversedMessage {
    UUID tenantId;
    String paymentId;
    String reversalId;
    String currency;
    Long amountMinor;
    Long feeMinor;
    Instant occurredAt;
}
