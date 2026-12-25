package com.anastasia.Anastasia_BackEnd.core.outbox;

/**
 * Hands an outbox event to whoever needs it. Throwing means the event was not delivered and will be retried.
 */
public interface OutboxEventDelivery {

    void deliver(Enum<?> eventType, OutboxEntity event);
}
