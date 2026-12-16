package com.tayyar.order;

import com.tayyar.auth.SessionPrincipal;

import java.util.Optional;
import java.util.UUID;

public interface OrderFulfillment {
    record LockedOrder(UUID id, UUID branchId, OrderStatus status, long version) {}

    /** Lock the order for the caller's fulfillment transaction. */
    Optional<LockedOrder> lockForFulfillment(UUID orderId);

    OrderDtos.View cancelBeforeDispatch(UUID orderId, long expectedVersion, SessionPrincipal administrator, String reason);

    OrderDtos.View transition(UUID orderId, long expectedVersion, OrderStatus target,
            TransitionActor actor, String reason);
}
