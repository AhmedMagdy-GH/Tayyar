package com.tayyar.admin;

import com.tayyar.auth.SessionPrincipal;
import com.tayyar.delivery.dispatch.DeliveryAssignmentService;
import com.tayyar.notification.NotificationService;
import com.tayyar.order.OrderFulfillment;
import com.tayyar.order.OrderStatus;
import com.tayyar.order.TransitionActor;
import com.tayyar.payment.PaymentFulfillment;
import com.tayyar.payment.PaymentMethod;
import com.tayyar.payment.PaymentStatus;
import com.tayyar.promotion.PromotionEvaluator;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.EnumSet;
import java.util.UUID;

@Service
class AdminOrderCancellationService {
    private static final EnumSet<OrderStatus> CANCELLABLE = EnumSet.of(
            OrderStatus.ACCEPTED, OrderStatus.PREPARING, OrderStatus.READY_FOR_PICKUP);
    private static final String CUSTOMER_REASON = "Cancelled by platform support";

    private final OrderFulfillment orders;
    private final DeliveryAssignmentService assignments;
    private final PaymentFulfillment payments;
    private final PromotionEvaluator promotions;
    private final NotificationService notifications;
    private final AdminAuditWriter audit;
    private final Clock clock;

    AdminOrderCancellationService(OrderFulfillment orders, DeliveryAssignmentService assignments,
            PaymentFulfillment payments, PromotionEvaluator promotions,
            NotificationService notifications, AdminAuditWriter audit, Clock clock) {
        this.orders = orders;
        this.assignments = assignments;
        this.payments = payments;
        this.promotions = promotions;
        this.notifications = notifications;
        this.audit = audit;
        this.clock = clock;
    }

    record Command(@NotNull @PositiveOrZero Long orderVersion, @NotBlank @Size(max = 1000) String reason) {}

    record Result(UUID orderId, long orderVersion, OrderStatus orderStatus, PaymentStatus paymentStatus) {}

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public Result cancel(SessionPrincipal actor, UUID orderId, Command command) {
        String reason = command.reason().strip();
        var order = orders.lockForFulfillment(orderId).orElseThrow(() -> AdminException.missing("ORDER"));
        if (order.status() == OrderStatus.CANCELLED
                && order.version() - 1 == command.orderVersion()
                && audit.previouslyCancelled(orderId, actor.id(), reason)) {
            return cancelled(orderId, order.version());
        }
        if (order.version() != command.orderVersion())
            throw AdminException.conflict("Order changed. Reload it before cancelling.");
        if (!CANCELLABLE.contains(order.status()))
            throw AdminException.conflict("Order is outside the pre-dispatch cancellation workflow.");
        if (assignments.hasActiveAssignmentForLockedOrder(orderId))
            throw AdminException.conflict("Use the existing delivery recovery workflow for assigned orders.");

        var payment = payments.lockSingleForFulfillment(orderId)
                .orElseThrow(() -> AdminException.conflict("Order has no single eligible payment."));
        if (payment.method() != PaymentMethod.CASH || payment.status() != PaymentStatus.PENDING)
            throw AdminException.conflict("Cancellation requires uncollected cash. Use financial recovery for other payments.");

        var identity = TransitionActor.user(actor);
        var updated = orders.transition(orderId, order.version(), OrderStatus.CANCELLED,
                identity, CUSTOMER_REASON);
        payments.transition(payment.id(), payment.version(), PaymentStatus.VOIDED, identity, CUSTOMER_REASON);
        var now = clock.instant();
        audit.record(actor.id(), AdminDtos.AdminAction.ORDER_CANCELLED, AdminDtos.AdminTarget.ORDER,
                orderId, reason, order.status().name(), updated.status().name(), now);
        notifications.platformOrderCancelled(orderId);
        // Write notifications before taking the promotion lock. A concurrent checkout can
        // already hold a customer lock while waiting for that same promotion.
        promotions.restoreForPlatformCancellation(orderId, now);
        return cancelled(orderId, updated.version());
    }

    private static Result cancelled(UUID orderId, long version) {
        return new Result(orderId, version, OrderStatus.CANCELLED, PaymentStatus.VOIDED);
    }
}
