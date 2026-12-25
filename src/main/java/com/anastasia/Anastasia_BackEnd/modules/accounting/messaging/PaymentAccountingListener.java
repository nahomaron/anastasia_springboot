package com.anastasia.Anastasia_BackEnd.modules.accounting.messaging;

import com.anastasia.Anastasia_BackEnd.common.i18n.LocalizedMessageService;
import com.anastasia.Anastasia_BackEnd.core.kafka.util.KafkaConsumerGroupNames;
import com.anastasia.Anastasia_BackEnd.core.kafka.util.KafkaHeaderNames;
import com.anastasia.Anastasia_BackEnd.modules.payments.domain.events.PaymentEventType;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import java.util.function.BiConsumer;

@Component
@ConditionalOnProperty(name = "app.kafka.enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
@Slf4j
public class PaymentAccountingListener {

    private final ObjectMapper objectMapper;
    private final PaymentAccountingHandler handler;
    private final LocalizedMessageService messageService;

    @KafkaListener(
            topics = "#{@kafkaTopicNameResolver.paymentsCaptured()}",
            groupId = KafkaConsumerGroupNames.ACCOUNTING
    )
    public void handlePaymentCaptured(ConsumerRecord<String, String> record) {
        post(record, handler::handlePaymentCaptured);
    }

    @KafkaListener(
            topics = "#{@kafkaTopicNameResolver.paymentsEvents()}",
            groupId = KafkaConsumerGroupNames.ACCOUNTING
    )
    public void handlePaymentEvent(ConsumerRecord<String, String> record) {
        Header eventType = record.headers().lastHeader(KafkaHeaderNames.EVENT_TYPE);
        // The topic also carries events that do not move money.
        if (eventType != null && PaymentEventType.PAYMENT_REFUNDED.name()
                .equals(new String(eventType.value(), StandardCharsets.UTF_8))) {
            post(record, handler::handlePaymentRefunded);
        }
    }

    private void post(ConsumerRecord<String, String> record, BiConsumer<UUID, JsonNode> posting) {
        try {
            posting.accept(tenantIdFromHeader(record), objectMapper.readTree(record.value()));
        } catch (Exception ex) {
            log.error("Failed to record payment event in accounting. key={} error={}", record.key(), ex.getMessage(), ex);
            // Let the container's error handler decide on retries / DLQ.
            throw new IllegalStateException(messageService.get(
                    "accounting.posting.failed",
                    "Accounting posting failed"
            ), ex);
        }
    }

    private UUID tenantIdFromHeader(ConsumerRecord<String, String> record) {
        Header header = record.headers().lastHeader(KafkaHeaderNames.TENANT_ID);
        return header == null || header.value().length == 0
                ? null
                : UUID.fromString(new String(header.value(), StandardCharsets.UTF_8));
    }
}
