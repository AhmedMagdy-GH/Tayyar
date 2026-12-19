package com.tayyar.payment;

import com.tayyar.order.TransitionActor;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.*;

class PaymentServiceTests {
    private final Instant now = Instant.parse("2026-12-17T08:00:00Z");
    private final PaymentStore store = mock(PaymentStore.class);
    private final PaymentService service = new PaymentService(store, Clock.fixed(now, ZoneOffset.UTC));

    @Test
    void closingAnOrderUsesThePaymentTransitionAndHistoryForEachPendingCashRecord() {
        UUID order = UUID.randomUUID();
        var first = new PaymentFulfillment.State(UUID.randomUUID(), PaymentMethod.CASH, PaymentStatus.PENDING, 0);
        var second = new PaymentFulfillment.State(UUID.randomUUID(), PaymentMethod.CASH, PaymentStatus.PENDING, 1);
        var actor = new TransitionActor(TransitionActor.Kind.USER, UUID.randomUUID());
        when(store.lockPendingCash(order)).thenReturn(List.of(first, second));

        service.voidPendingCashForClosedOrder(order, actor, "  Order closed  ");

        var calls = inOrder(store);
        calls.verify(store).lockPendingCash(order);
        for (var payment : List.of(first, second)) {
            calls.verify(store).transition(payment, PaymentStatus.VOIDED, now);
            calls.verify(store).history(payment.id(), PaymentStatus.PENDING, PaymentStatus.VOIDED,
                    actor, "Order closed", now);
        }
        calls.verifyNoMoreInteractions();
    }

    @Test
    void closingAnOrderWithoutPendingCashWritesNothing() {
        UUID order = UUID.randomUUID();
        when(store.lockPendingCash(order)).thenReturn(List.of());

        service.voidPendingCashForClosedOrder(order, TransitionActor.system(), "Order closed");

        verify(store).lockPendingCash(order);
        verifyNoMoreInteractions(store);
    }
}
