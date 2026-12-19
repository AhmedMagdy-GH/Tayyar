package com.tayyar.restaurant;

import com.tayyar.auth.SessionPrincipal;

import java.util.UUID;

/** Scope an operation to a restaurant the actor can manage and expose its operational status. */
public interface ManagedRestaurantAccess {
    RestaurantStatus requireStatus(UUID restaurant, SessionPrincipal actor);
}
