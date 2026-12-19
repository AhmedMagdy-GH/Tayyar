package com.tayyar.checkout;

import com.tayyar.address.AddressDtos;
import com.tayyar.address.AddressService;
import com.tayyar.auth.SessionPrincipal;
import com.tayyar.cart.CartCheckout;
import com.tayyar.cart.CartDtos;
import com.tayyar.cart.CartException;
import com.tayyar.delivery.zone.DeliveryDtos;
import com.tayyar.delivery.zone.ServiceabilityService;
import com.tayyar.order.MoneyRules;
import com.tayyar.order.OrderDtos;
import com.tayyar.order.OrderException;
import com.tayyar.order.OrderService;
import com.tayyar.order.OrderStatus;
import com.tayyar.order.TransitionActor;
import com.tayyar.payment.PaymentDtos;
import com.tayyar.payment.PaymentMethod;
import com.tayyar.payment.PaymentService;
import com.tayyar.promotion.PromotionEvaluator;
import com.tayyar.promotion.PromotionRules;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.Optional;
import java.time.Clock;
import java.time.Instant;

@Service
@PreAuthorize("hasRole('CUSTOMER')")
public class CheckoutService {
    private final CartCheckout carts;
    private final AddressService addresses;
    private final ServiceabilityService serviceability;
    private final CheckoutStore store;
    private final OrderService orders;
    private final PaymentService payments;
    private final PromotionEvaluator promotions;
    private final Clock clock;

    public CheckoutService(
            CartCheckout carts,
            AddressService addresses,
            ServiceabilityService serviceability,
            CheckoutStore store,
            OrderService orders,
            PaymentService payments,
            PromotionEvaluator promotions,
            Clock clock) {
        this.carts = carts;
        this.addresses = addresses;
        this.serviceability = serviceability;
        this.store = store;
        this.orders = orders;
        this.payments = payments;
        this.promotions = promotions;
        this.clock = clock;
    }

    private record Prepared(
            CartCheckout.Purchase purchase, OrderDtos.AddressSnapshot address,
            PromotionEvaluator.Applied promotion, CheckoutDtos.Quote quote, Instant pricedAt) {}

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public CheckoutDtos.Quote quote(SessionPrincipal actor, CheckoutDtos.Request input) {
        String promotionCode = validateSelections(input);
        lockCustomer(actor);
        return prepare(actor, input, promotionCode, false).quote();
    }

    public static void validateKey(String key) {
        if (key == null || !key.matches("[A-Za-z0-9_-]{16,128}"))
            throw new CheckoutException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_IDEMPOTENCY_KEY",
                    "Idempotency-Key must contain 16–128 ASCII letters, digits, underscores or"
                            + " hyphens");
    }

    @Transactional(readOnly = true)
    public Optional<CheckoutDtos.Summary> committedReceipt(
            SessionPrincipal actor, String key, CheckoutDtos.Request input) {
        validateKey(key);
        String promotionCode = validateSelections(input);
        return store.receipt(actor.id(), key).map(receipt -> {
            store.requireActiveCustomer(actor.id());
            return matchingReceipt(receipt, input, promotionCode);
        });
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public CheckoutDtos.Summary checkout(
            SessionPrincipal actor, String key, CheckoutDtos.Request input) {
        validateKey(key);
        String promotionCode = validateSelections(input);
        lockCustomer(actor);
        var previous = store.receipt(actor.id(), key);
        if (previous.isPresent()) return matchingReceipt(previous.get(), input, promotionCode);
        var prepared = prepare(actor, input, promotionCode, true);
        if (!prepared.quote().version().equals(input.quoteVersion()))
            throw CheckoutException.conflict(
                    "QUOTE_CONFIRMATION_REQUIRED",
                    "Review and confirm the current delivery fee, discount and total");
        var branch = prepared.purchase().view().branch();
        var actorIdentity = TransitionActor.user(actor);
        var order =
                orders.create(
                                new OrderDtos.Draft(
                                        actor.id(),
                                        branch.restaurantId(),
                                        branch.id(),
                                        OrderStatus.PLACED,
                                        prepared.purchase().view().items().stream()
                                                .map(
                                                        line ->
                                                                new OrderDtos.PurchaseItem(
                                                                        line.menuItemId(),
                                                                        line.name(),
                                                                        line.currentUnitPrice(),
                                                                        line.quantity()))
                                                .toList(),
                                        prepared.address(),
                                        prepared.quote().deliveryFee(),
                                        prepared.quote().discountTotal()),
                                actorIdentity)
                        .order();
        if (prepared.promotion() != null)
            promotions.redeem(prepared.promotion(), actor.id(), order.id(), prepared.pricedAt());
        var payment =
                payments.create(
                        new PaymentDtos.Create(order.id(), PaymentMethod.CASH, null, null),
                        actorIdentity);
        if (!carts.consume(prepared.purchase(), prepared.pricedAt()))
            throw CheckoutException.conflict("STALE_CART", "Cart changed; reload and retry");
        store.complete(actor.id(), key, input, order.id(), payment.id(), promotionCode,
                order.createdAt());
        var money = order.money();
        return new CheckoutDtos.Summary(
                order.id(),
                order.status().name(),
                payment.method().name(),
                payment.status().name(),
                money.merchandiseSubtotal(),
                money.deliveryFee(),
                money.discountTotal(),
                money.finalTotal(),
                money.currency(),
                order.createdAt());
    }

    private static String validateSelections(CheckoutDtos.Request input) {
        if (input == null
                || input.cartId() == null
                || input.cartVersion() == null
                || input.cartVersion() < 0
                || input.savedAddressId() == null
                || input.paymentMethod() == null)
            throw new CheckoutException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_REQUEST",
                    "Checkout selections and current cart version are required");
        return input.promotionCode() == null ? null : PromotionRules.code(input.promotionCode());
    }

    private void lockCustomer(SessionPrincipal actor) {
        carts.lockCustomer(actor.id());
        store.requireActiveCustomer(actor.id());
    }

    private CheckoutDtos.Summary matchingReceipt(CheckoutStore.Receipt receipt,
            CheckoutDtos.Request input, String promotionCode) {
        if (!receipt.cart().equals(input.cartId())
                || receipt.version() != input.cartVersion()
                || !receipt.address().equals(input.savedAddressId())
                || !receipt.method().equals(input.paymentMethod().name())
                || !Objects.equals(receipt.promotionCode(), promotionCode)
                || !Objects.equals(receipt.quoteVersion(), input.quoteVersion()))
            throw CheckoutException.conflict("IDEMPOTENCY_MISMATCH",
                    "Idempotency key was already used for different checkout selections");
        return receipt.summary();
    }

    private Prepared prepare(SessionPrincipal actor, CheckoutDtos.Request input, String promotionCode,
            boolean lockPromotionForPurchase) {
        if (input.paymentMethod() != PaymentMethod.CASH)
            throw CheckoutException.conflict(
                    "PAYMENT_METHOD_UNAVAILABLE", "CARD checkout is not available; select CASH");
        var purchase = prepareCart(actor, input);
        if (!purchase.deliveryModel().supportsCheckout())
            throw CheckoutException.conflict(
                    "DELIVERY_MODEL_UNAVAILABLE", "This branch does not support Tayyar checkout");
        var view = purchase.view();
        var branch = view.branch();
        if (view.items().isEmpty())
            throw CheckoutException.conflict("EMPTY_CART", "Add an item before checkout");
        if (!view.branch().openNow())
            throw CheckoutException.conflict(
                    "BRANCH_NOT_ACCEPTING", "Branch is not accepting orders now");
        if (view.items().stream().anyMatch(line -> !line.currentlyAvailable()))
            throw CheckoutException.conflict(
                    "ITEM_UNAVAILABLE", "Cart contains unavailable items; review your cart");
        if (view.items().stream().anyMatch(CartDtos.Line::priceChanged))
            throw CheckoutException.conflict(
                    "PRICE_RECONFIRMATION_REQUIRED",
                    "Prices changed; review your cart and explicitly reconfirm prices");
        var address = addresses.lockForCheckout(actor, input.savedAddressId()).orElseThrow(CheckoutException::missing);
        if (address.deliveryZoneId() == null)
            throw CheckoutException.conflict("ADDRESS_ZONE_REQUIRED", "Select a managed delivery zone for the saved address");
        var delivery = serviceability.lockQuote(address.deliveryZoneId(), branch.id())
                .filter(candidate -> candidate.eligibility().serviceable())
                .orElseThrow(() -> CheckoutException.conflict(
                        "NOT_SERVICEABLE", "Branch cannot deliver to the selected address zone"));
        var snapshot = validateSavedAddress(address, delivery);
        var eligibility = delivery.eligibility();
        var fee = eligibility.deliveryFee();
        BigDecimal subtotal;
        try {
            subtotal = MoneyRules.amount(view.merchandiseSubtotal(), "Merchandise subtotal");
        } catch (OrderException exception) {
            throw totalOutOfRange();
        }
        if (subtotal.compareTo(eligibility.minimumOrder()) < 0)
            throw CheckoutException.conflict(
                    "MINIMUM_ORDER_NOT_MET",
                    "Merchandise subtotal is below the delivery minimum; add items");
        Instant pricedAt = clock.instant();
        PromotionEvaluator.Applied applied = promotionCode == null
                ? null
                : promotions.evaluate(branch.restaurantId(), actor.id(), promotionCode, subtotal, pricedAt,
                        lockPromotionForPurchase);
        BigDecimal discount = applied == null
                ? BigDecimal.ZERO.setScale(2) : applied.discount();
        try {
            var terms = CheckoutQuoteTerms.quote(actor.id(), input, address.version(), promotionCode,
                    subtotal, fee, discount);
            return new Prepared(purchase, snapshot, applied, terms, pricedAt);
        } catch (OrderException exception) {
            throw totalOutOfRange();
        }
    }

    private static CheckoutException totalOutOfRange() {
        return CheckoutException.conflict(
                "TOTAL_OUT_OF_RANGE", "Cart total exceeds supported amount; reduce quantities");
    }

    private CartCheckout.Purchase prepareCart(SessionPrincipal actor, CheckoutDtos.Request input) {
        try {
            return carts.prepare(actor.id(), input.cartId(), input.cartVersion())
                    .orElseThrow(() -> CheckoutException.conflict("STALE_CART", "Cart changed; reload and retry"));
        } catch (CartException error) {
            if (error.status() == HttpStatus.NOT_FOUND) throw CheckoutException.missing();
            throw error;
        }
    }

    private OrderDtos.AddressSnapshot validateSavedAddress(AddressDtos.View address, DeliveryDtos.CheckoutQuote quote) {
        try {
            return orders.validateAddressSnapshot(addressSnapshot(address, quote));
        } catch (OrderException invalid) {
            throw CheckoutException.conflict("INVALID_SAVED_ADDRESS", "Edit the saved delivery address before checkout");
        }
    }

    private static OrderDtos.AddressSnapshot addressSnapshot(AddressDtos.View address, DeliveryDtos.CheckoutQuote quote) {
        var profile = address.profile();
        return new OrderDtos.AddressSnapshot(
                profile.label(), profile.street(), profile.building(), profile.floor(), profile.apartment(),
                profile.landmark(), profile.instructions(), profile.city(), profile.region(), profile.postalCode(),
                profile.countryCode(), profile.latitude(), profile.longitude(), address.deliveryZoneId(),
                quote.zoneName(), quote.cityName());
    }
}
