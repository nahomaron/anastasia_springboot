package com.anastasia.Anastasia_BackEnd.UnitTests.service;

import com.anastasia.Anastasia_BackEnd.common.i18n.LocalizedMessageService;
import com.anastasia.Anastasia_BackEnd.core.kafka.util.KafkaHeaderNames;
import com.anastasia.Anastasia_BackEnd.modules.accounting.messaging.PaymentAccountingHandler;
import com.anastasia.Anastasia_BackEnd.modules.accounting.messaging.PaymentAccountingListener;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

class PaymentAccountingListenerUnitTest {

    private final PaymentAccountingHandler handler = mock(PaymentAccountingHandler.class);
    private final PaymentAccountingListener listener = new PaymentAccountingListener(
            new ObjectMapper(), handler, mock(LocalizedMessageService.class));
    private final UUID tenantId = UUID.randomUUID();

    @Test
    void onlyReversalsArePostedFromTheGeneralPaymentTopic() {
        listener.handlePaymentEvent(event("PAYMENT_REVERSED"));
        listener.handlePaymentEvent(event("SUBSCRIPTION_ACTIVATED"));

        verify(handler).handlePaymentReversed(eq(tenantId), any());
        verifyNoMoreInteractions(handler);
    }

    private ConsumerRecord<String, String> event(String type) {
        ConsumerRecord<String, String> record = new ConsumerRecord<>("payments.events", 0, 0, "key", "{}");
        record.headers().add(KafkaHeaderNames.TENANT_ID, tenantId.toString().getBytes(StandardCharsets.UTF_8));
        record.headers().add(KafkaHeaderNames.EVENT_TYPE, type.getBytes(StandardCharsets.UTF_8));
        return record;
    }
}
