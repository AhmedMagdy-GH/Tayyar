package com.tayyar.delivery.dispatch;

import static com.tayyar.delivery.dispatch.DriverOperationsDtos.*;

import com.tayyar.auth.SessionPrincipal;
import com.tayyar.notification.NotificationService;
import com.tayyar.order.OrderFulfillment;
import com.tayyar.order.OrderStatus;
import com.tayyar.order.TransitionActor;
import com.tayyar.payment.PaymentMethod;
import com.tayyar.payment.PaymentFulfillment;
import com.tayyar.payment.PaymentStatus;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.UUID;

@Service
class DeliveryRecoveryService {
    private final DriverOperationsStore store;
    private final OrderFulfillment orders;
    private final PaymentFulfillment payments;
    private final NotificationService notifications;
    private final Clock clock;

    DeliveryRecoveryService(
            DriverOperationsStore store, OrderFulfillment orders, PaymentFulfillment payments,
            NotificationService notifications, Clock clock) {
        this.store = store;
        this.orders = orders;
        this.payments = payments;
        this.notifications = notifications;
        this.clock = clock;
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public Recovery fail(SessionPrincipal actor, UUID orderId, RecoveryRequest input) {
        if (!Boolean.TRUE.equals(input.noCashCollected()))
            throw DriverOperationsException.invalid("Confirm that no cash was collected");
        String reason = input.reason().strip();
        var order = orders.lockForFulfillment(orderId)
                .orElseThrow(DriverOperationsException::missing);
        if (order.status() == OrderStatus.DELIVERY_FAILED
                && order.version() - 1 == input.orderVersion()) {
            var previous = store.failedAssignment(
                    orderId, actor.id(), reason, input.assignmentVersion() + 1)
                    .orElseThrow(DeliveryRecoveryService::changed);
            return result(orderId, order.version(), previous.id(), previous.version());
        }

        if (order.version() != input.orderVersion()) throw changed();
        if (order.status() != OrderStatus.READY_FOR_PICKUP
                && order.status() != OrderStatus.OUT_FOR_DELIVERY)
            throw DriverOperationsException.conflict("Order is outside the delivery recovery workflow");
        var assignment = store.findActiveAssignment(orderId, true)
                .orElseThrow(() -> DriverOperationsException.conflict("Order has no active assignment"));
        if (assignment.version() != input.assignmentVersion()) throw changed();
        var driver = store.lockDriver(assignment.driverId());
        if (driver.state() != DriverState.BUSY)
            throw DriverOperationsException.conflict("Driver is not busy with this delivery");
        var payment = payments.lockSingleForFulfillment(orderId)
                .orElseThrow(() -> DriverOperationsException.conflict("Order payment is not operationally eligible"));
        if (payment.method() != PaymentMethod.CASH || payment.status() != PaymentStatus.PENDING)
            throw DriverOperationsException.conflict("Delivery recovery requires uncollected cash");

        var identity = TransitionActor.user(actor);
        var updatedOrder = orders.transition(orderId, order.version(), OrderStatus.DELIVERY_FAILED,
                identity, "Delivery could not be completed");
        payments.transition(payment.id(), payment.version(), PaymentStatus.VOIDED, identity, reason);
        var now = clock.instant();
        store.failAssignment(assignment, actor.id(), reason, now);
        store.changeDriverState(driver, DriverState.AVAILABLE, actor.id(), reason, now);
        notifications.orderTransition(orderId, OrderStatus.DELIVERY_FAILED);
        return result(orderId, updatedOrder.version(), assignment.id(), assignment.version() + 1);
    }

    private static DriverOperationsException changed() {
        return DriverOperationsException.conflict("Order or assignment changed; reload and retry");
    }

    private static Recovery result(UUID orderId, long orderVersion, UUID assignmentId, long assignmentVersion) {
        return new Recovery(orderId, OrderStatus.DELIVERY_FAILED, orderVersion, assignmentId,
                AssignmentStatus.FAILED, assignmentVersion, PaymentStatus.VOIDED);
    }
}
