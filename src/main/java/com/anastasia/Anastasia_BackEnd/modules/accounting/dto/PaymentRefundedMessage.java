package com.anastasia.Anastasia_BackEnd.modules.accounting.dto;

import lombok.Builder;
import lombok.Value;

import java.time.Instant;
import java.util.UUID;

@Value
@Builder
public class PaymentRefundedMessage {
    UUID tenantId;
    String paymentId;
    String currency;
    Long amountMinor;
    Long totalRefundedMinor;
    Instant refundedAt;
}
