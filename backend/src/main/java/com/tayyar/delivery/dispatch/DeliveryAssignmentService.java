package com.tayyar.delivery.dispatch;

import static com.tayyar.delivery.dispatch.DriverOperationsDtos.*;

import com.tayyar.auth.SessionPrincipal;
import com.tayyar.order.OrderFulfillment;
import com.tayyar.order.OrderStatus;
import com.tayyar.notification.NotificationService;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

@Service
public class DeliveryAssignmentService {
    private final DriverOperationsStore store;
    private final OrderFulfillment orders;
    private final Clock clock;
    private final NotificationService notifications;

    public DeliveryAssignmentService(
            DriverOperationsStore store, OrderFulfillment orders, Clock clock,
            NotificationService notifications) {
        this.store = store;
        this.orders = orders;
        this.clock = clock;
        this.notifications = notifications;
    }

    /** Caller has already locked the order through OrderFulfillment. */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean hasActiveAssignmentForLockedOrder(UUID orderId) {
        return store.findActiveAssignment(orderId, true).isPresent();
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public Assignment assign(SessionPrincipal actor, AssignmentRequest input) {
        var order = orders.lockForFulfillment(input.orderId())
                .orElseThrow(DriverOperationsException::missing);
        if (order.version() != input.orderVersion())
            throw DriverOperationsException.conflict("Order changed; reload and retry");
        if (order.status() != OrderStatus.READY_FOR_PICKUP)
            throw DriverOperationsException.conflict("Order is not ready for Driver assignment");
        if (!"TAYYAR_DELIVERY".equals(store.lockDeliveryModel(order.branchId())))
            throw DriverOperationsException.conflict(
                    "Platform Drivers cannot be assigned to this delivery model");
        if (store.findActiveAssignment(order.id(), true).isPresent())
            throw DriverOperationsException.conflict("Order already has an active assignment");
        var driver = store.lockDriver(input.driverId());
        if (driver.state() != DriverState.AVAILABLE)
            throw DriverOperationsException.conflict("Driver is not available");
        Instant now = clock.instant();
        Assignment assignment =
                store.createAssignment(order.id(), input.driverId(), actor.id(), now);
        store.changeDriverState(
                driver, DriverState.BUSY, actor.id(), "Active delivery assigned", now);
        notifications.deliveryAssigned(assignment.assignmentId(), input.driverId(), order.id());
        return assignment;
    }
}
