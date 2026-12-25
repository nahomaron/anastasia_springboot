package com.anastasia.Anastasia_BackEnd.core.notification.listener;

import com.anastasia.Anastasia_BackEnd.core.kafka.util.KafkaConsumerGroupNames;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.kafka.enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
public class PaymentKafkaListener {

    private final PaymentNotificationHandler handler;

    @KafkaListener(topics = "#{@kafkaTopicNameResolver.paymentsCaptured()}", groupId = KafkaConsumerGroupNames.NOTIFICATIONS)
    public void handlePaymentCaptured(JsonNode payload) {
        handler.handlePaymentCaptured(payload);
    }

    @KafkaListener(topics = "#{@kafkaTopicNameResolver.subscriptionsActivated()}", groupId = KafkaConsumerGroupNames.NOTIFICATIONS)
    public void handleSubscriptionActivated(JsonNode payload) {
        handler.handleSubscriptionActivated(payload);
    }

    @KafkaListener(topics = "#{@kafkaTopicNameResolver.subscriptionsCanceled()}", groupId = KafkaConsumerGroupNames.NOTIFICATIONS)
    public void handleSubscriptionCanceled(JsonNode payload) {
        handler.handleSubscriptionCanceled(payload);
    }
}
