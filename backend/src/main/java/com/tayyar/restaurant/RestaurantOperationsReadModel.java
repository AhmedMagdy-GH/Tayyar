package com.tayyar.restaurant;

import com.tayyar.auth.SessionPrincipal;

import java.util.List;

public interface RestaurantOperationsReadModel {
    List<RestaurantOperationsDtos.RestaurantContext> contexts(SessionPrincipal actor);
}
