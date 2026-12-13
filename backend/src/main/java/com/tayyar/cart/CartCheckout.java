package com.tayyar.cart;

import com.tayyar.branch.DeliveryModel;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Cart operations that must participate in the caller's purchase transaction. */
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class CartCheckout {
    public record Purchase(CartDtos.View view, DeliveryModel deliveryModel) {}

    private final CartStore store;
    private final CartQuery query;
    private final CartValidationLocks locks;
    private final Clock clock;

    CartCheckout(CartStore store, CartQuery query, CartValidationLocks locks, Clock clock) {
        this.store = store;
        this.query = query;
        this.locks = locks;
        this.clock = clock;
    }

    /** Serialize with cart mutations before inspecting or replaying a receipt. */
    public void lockCustomer(UUID customer) {
        store.lockCustomer(customer);
    }

    /** Read the current purchase inputs while holding their version and configuration locks. */
    public Optional<Purchase> prepare(UUID customer, UUID id, long version) {
        if (!store.owns(customer, id)) throw CartException.missing();
        return store.lockActive(customer)
                .filter(cart -> cart.id().equals(id) && cart.version() == version)
                .map(cart -> {
                    var model = locks.lock(cart);
                    var view = query.active(customer, clock.instant()).orElseThrow(CartException::missing);
                    return new Purchase(view, model);
                });
    }

    public boolean consume(Purchase purchase, Instant now) {
        return store.consume(purchase.view().id(), purchase.view().version(), now);
    }
}
