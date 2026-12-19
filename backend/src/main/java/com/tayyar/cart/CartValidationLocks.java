package com.tayyar.cart;

import com.tayyar.branch.BranchJournal;
import com.tayyar.branch.DeliveryModel;
import com.tayyar.menu.MenuJournal;
import com.tayyar.restaurant.RestaurantJournal;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.UUID;

/** Acquire purchase locks in restaurant, branch, menu, cart-line order. */
@Repository
class CartValidationLocks {
    private final JdbcTemplate jdbc;
    private final RestaurantJournal restaurants;
    private final BranchJournal branches;
    private final MenuJournal menus;

    CartValidationLocks(JdbcTemplate jdbc, RestaurantJournal restaurants, BranchJournal branches, MenuJournal menus) {
        this.jdbc = jdbc;
        this.restaurants = restaurants;
        this.branches = branches;
        this.menus = menus;
    }

    public DeliveryModel lock(CartStore.LockedCart cart) {
        restaurants.lockForPurchase(cart.restaurant());
        var deliveryModel = branches.lockForPurchase(cart.branch());
        var items = jdbc.queryForList("SELECT menu_item_id FROM cart_items WHERE cart_id=?", UUID.class, cart.id());
        menus.lockForPurchase(cart.restaurant(), cart.branch(), items);
        jdbc.queryForList("SELECT id FROM cart_items WHERE cart_id=? ORDER BY id FOR UPDATE", UUID.class, cart.id());
        return deliveryModel;
    }
}
