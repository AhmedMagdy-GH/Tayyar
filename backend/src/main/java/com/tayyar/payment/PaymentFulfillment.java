package com.tayyar.payment;

import com.tayyar.order.TransitionActor;

import java.util.Optional;
import java.util.UUID;

public interface PaymentFulfillment {
    record State(UUID id, PaymentMethod method, PaymentStatus status, long version) {}

    /** Lock the single payment on the order within the caller's fulfillment transaction. */
    Optional<State> lockSingleForFulfillment(UUID orderId);

    PaymentDtos.View transition(UUID paymentId, long expectedVersion, PaymentStatus target,
            TransitionActor actor, String reason);
}
