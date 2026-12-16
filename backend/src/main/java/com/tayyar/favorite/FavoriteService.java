package com.tayyar.favorite;

import static com.tayyar.favorite.FavoriteDtos.*;
import com.tayyar.auth.SessionPrincipal;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Clock;
import java.util.List;
import java.util.UUID;

@Service
@PreAuthorize("hasRole('CUSTOMER')")
@Transactional(readOnly = true)
class FavoriteService {
    private final FavoriteStore store;
    private final Clock clock;
    FavoriteService(FavoriteStore store, Clock clock) { this.store = store; this.clock = clock; }

    Page list(SessionPrincipal actor, FavoriteParameters p) { return store.list(actor.id(), p); }
    Membership membership(SessionPrincipal actor, List<UUID> restaurants) {
        if (restaurants.isEmpty() || restaurants.size() > 100 || restaurants.stream().anyMatch(id -> id == null))
            throw FavoriteException.invalid("Provide between one and 100 restaurant IDs");
        return new Membership(store.savedRestaurants(actor.id(), restaurants.stream().distinct().toList()));
    }

    @Transactional void add(SessionPrincipal actor, UUID restaurant) { store.add(actor.id(), restaurant, clock.instant()); }
    @Transactional void remove(SessionPrincipal actor, UUID restaurant) { store.remove(actor.id(), restaurant); }
}
