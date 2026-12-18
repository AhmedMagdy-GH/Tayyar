package com.tayyar.cart;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.tayyar.support.PostgresIntegrationTest;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.*;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.jdbc.core.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import tools.jackson.databind.*;

import java.math.BigDecimal;
import java.net.*;
import java.net.http.*;
import java.nio.file.*;
import java.sql.*;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"tayyar.identity.login-limit=1000", "tayyar.identity.csrf-limit=1000"})
class CheckoutIT extends PostgresIntegrationTest {
    static final String PASSWORD = "Cart integration password!";

    @Value("${local.server.port}")
    int port;

    @Autowired ObjectMapper json;
    @MockitoSpyBean JdbcTemplate jdbc;
    @Autowired PasswordEncoder passwords;
    @Autowired PlatformTransactionManager transactions;
    @MockitoSpyBean CartStore store;
    @MockitoSpyBean com.tayyar.order.OrderStore orderStore;
    @MockitoSpyBean com.tayyar.payment.PaymentService paymentStore;
    @Autowired com.tayyar.order.OrderService orders;
    @MockitoSpyBean java.time.Clock clock;

    UUID customer, restaurant, branch, menu, category, item;
    Browser browser;
    final HttpClient http = HttpClient.newHttpClient();

    record Account(UUID id, Browser browser) {}

    class Browser {
        String cookie;
        String token;
        String key;

        HttpResponse<String> send(String method, String path, Object input) throws Exception {
            var request =
                    HttpRequest.newBuilder(
                            URI.create("http://localhost:" + port + "/api/v1" + path));
            if (key != null) request.header("Idempotency-Key", key);
            if (cookie != null) request.header("Cookie", cookie);
            if (token != null) request.header("X-CSRF-TOKEN", token);
            if (input != null) request.header("Content-Type", "application/json");
            var response =
                    http.send(
                            request.method(
                                            method,
                                            input == null
                                                    ? HttpRequest.BodyPublishers.noBody()
                                                    : HttpRequest.BodyPublishers.ofString(
                                                            json.writeValueAsString(input)))
                                    .build(),
                            HttpResponse.BodyHandlers.ofString());
            for (String value : response.headers().allValues("Set-Cookie"))
                if (value.startsWith("SESSION=")) cookie = value.substring(0, value.indexOf(';'));
            return response;
        }

        void csrf() throws Exception {
            var response = send("GET", "/auth/csrf", null);
            assertThat(response.statusCode()).isEqualTo(200);
            token = json.readTree(response.body()).get("token").asText();
        }
    }

    @BeforeEach
    void fixture() throws Exception {
        doReturn(Instant.parse("2026-09-11T09:00:00Z")).when(clock).instant();
        customer = accountRow("CUSTOMER");
        restaurant = restaurant(customer, "Cart Kitchen");
        branch = branch(restaurant, "Primary");
        menu = UUID.randomUUID();
        category = UUID.randomUUID();
        item = UUID.randomUUID();
        new TransactionTemplate(transactions)
                .executeWithoutResult(
                        status -> {
                            jdbc.update(
                                    "INSERT INTO"
                                        + " restaurant_menus(id,restaurant_id,name,created_at,updated_at)"
                                        + " VALUES (?,?,'Main',now(),now())",
                                    menu,
                                    restaurant);
                            jdbc.update(
                                    "INSERT INTO"
                                        + " menu_categories(id,menu_id,restaurant_id,name,position,created_at,updated_at)"
                                        + " VALUES (?,?,?,'Meals',0,now(),now())",
                                    category,
                                    menu,
                                    restaurant);
                            addItem(item, category, restaurant, "Chicken", "80.00", 0);
                        });
        browser = login(customer);
    }

    UUID accountRow(String... roles) {
        UUID id = UUID.randomUUID();
        jdbc.update(
                "INSERT INTO"
                        + " users(id,full_name,email,password_hash,status,created_at,updated_at)"
                        + " VALUES (?,'Cart User',?,?,'ACTIVE',now(),now())",
                id,
                id + "@example.com",
                passwords.encode(PASSWORD));
        for (String role : roles)
            jdbc.update("INSERT INTO user_roles(user_id,role_name) VALUES (?,?)", id, role);
        return id;
    }

    UUID restaurant(UUID owner, String name) {
        UUID application = UUID.randomUUID();
        UUID id = UUID.randomUUID();
        new TransactionTemplate(transactions)
                .executeWithoutResult(
                        status -> {
                            jdbc.update(
                                    "INSERT INTO"
                                        + " restaurant_applications(id,applicant_id,status,current_revision,created_at,updated_at)"
                                        + " VALUES (?,?,'APPROVED',1,now(),now())",
                                    application,
                                    owner);
                            jdbc.update(
                                    "INSERT INTO application_submissions VALUES (?,1,?,'Cart"
                                            + " test',now())",
                                    application,
                                    name);
                            jdbc.update(
                                    "INSERT INTO"
                                        + " restaurants(id,application_id,name,description,status,created_at,updated_at)"
                                        + " VALUES (?,?,?,'Public','ACTIVE',now(),now())",
                                    id,
                                    application,
                                    name);
                            jdbc.update(
                                    "INSERT INTO restaurant_memberships VALUES (?,?,'OWNER',now())",
                                    id,
                                    owner);
                        });
        return id;
    }

    UUID branch(UUID restaurantId, String name) {
        UUID id = UUID.randomUUID();
        jdbc.update(
                """
INSERT INTO branches(id,restaurant_id,name,address_line1,city,country_code,timezone,delivery_model,status,created_at,updated_at)
VALUES (?,?,?,'Street','Cairo','EG','Africa/Cairo','TAYYAR_DELIVERY','ACTIVE',now(),now())
""",
                id,
                restaurantId,
                name);
        return id;
    }

    void addItem(
            UUID id, UUID categoryId, UUID restaurantId, String name, String price, int position) {
        jdbc.update(
                "INSERT INTO"
                    + " menu_items(id,category_id,restaurant_id,name,base_price,position,created_at,updated_at)"
                    + " VALUES (?,?,?,?,?,?,now(),now())",
                id,
                categoryId,
                restaurantId,
                name,
                new BigDecimal(price),
                position);
    }

    Browser login(UUID account) throws Exception {
        var result = new Browser();
        result.csrf();
        var response =
                result.send(
                        "POST",
                        "/auth/session",
                        Map.of("email", account + "@example.com", "password", PASSWORD));
        assertThat(response.statusCode()).as(response.body()).isEqualTo(204);
        result.csrf();
        return result;
    }

    JsonNode body(HttpResponse<String> response, int status) throws Exception {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
        return response.body().isBlank() ? null : json.readTree(response.body());
    }

    Map<String, Object> add(UUID branchId, UUID itemId, int quantity, Long version) {
        var result = new HashMap<String, Object>();
        result.put("branchId", branchId);
        result.put("menuItemId", itemId);
        result.put("quantity", quantity);
        if (version != null) {
            result.put(
                    "cartId",
                    jdbc.queryForObject(
                            "SELECT id FROM carts WHERE customer_id=? AND status='ACTIVE'",
                            UUID.class,
                            customer));
            result.put("cartVersion", version);
        }
        return result;
    }

    JsonNode first() throws Exception {
        return body(browser.send("POST", "/cart/items", add(branch, item, 1, null)), 201);
    }

    @Test
    void successfulCheckoutReadQueryCountDoesNotGrowWithCartLines() throws Exception {
        ready();
        approvedRequest = approveQuote(browser, request());
        clearInvocations(jdbc);
        checkout(201);
        long single = readCalls();
        cart = first();
        for (int position = 1; position <= 4; position++) {
            UUID next = UUID.randomUUID();
            addItem(next, category, restaurant, "Item " + position, "10", position);
            cart =
                    body(
                            browser.send(
                                    "POST",
                                    "/cart/items",
                                    add(branch, next, 1, cart.get("version").asLong())),
                            200);
        }
        browser.key = UUID.randomUUID().toString();
        approvedRequest = approveQuote(browser, request());
        clearInvocations(jdbc);
        checkout(201);
        long multiple = readCalls();
        assertThat(multiple).isEqualTo(single);
        assertThat(single).isPositive();
        Files.writeString(
                Path.of("target/checkout-query-review.txt"),
                "JdbcTemplate read invocations (including delegating overloads): one line="
                        + single
                        + ", five lines="
                        + multiple
                        + "\n"
                        + "Item revalidation: one bounded joined CartQuery line query; purchase"
                        + " item insertion: one JDBC batch.\n"
                        + String.join(
                                "\n",
                                jdbc.queryForList(
                                        "EXPLAIN SELECT order_id FROM checkout_receipts WHERE"
                                                + " customer_id=? AND idempotency_key=?",
                                        String.class,
                                        customer,
                                        browser.key))
                        + "\n"
                        + String.join(
                                "\n",
                                jdbc.queryForList(
                                        "EXPLAIN SELECT id FROM cart_items WHERE cart_id=?",
                                        String.class,
                                        cartId())));
    }

    long readCalls() {
        return mockingDetails(jdbc).getInvocations().stream()
                .filter(inv -> inv.getMethod().getName().startsWith("query"))
                .count();
    }

    UUID city, zone, address, rule;
    JsonNode cart;
    Map<String, Object> approvedRequest;

    void ready() throws Exception {
        approvedRequest = null;
        city = UUID.randomUUID();
        zone = UUID.randomUUID();
        address = UUID.randomUUID();
        rule = UUID.randomUUID();
        jdbc.update(
                "INSERT INTO cities(id,name,active,created_at,updated_at) VALUES (?,"
                        + " ?,true,now(),now())",
                city,
                "City " + city);
        jdbc.update(
                "INSERT INTO delivery_zones(id,city_id,name,active,created_at,updated_at) VALUES"
                        + " (?,?,'Zone',true,now(),now())",
                zone,
                city);
        jdbc.update(
                "INSERT INTO"
                    + " branch_delivery_zones(id,branch_id,delivery_zone_id,delivery_fee,minimum_order,eta_min_minutes,eta_max_minutes,enabled,created_at,updated_at)"
                    + " VALUES (?,?,?,20,60,20,40,true,now(),now())",
                rule,
                branch,
                zone);
        jdbc.update(
                "INSERT INTO"
                    + " customer_addresses(id,user_id,label,street,building,city,country_code,delivery_zone_id,created_at,updated_at)"
                    + " VALUES (?,?,'Home','Original Street','12','Cairo','EG',?,now(),now())",
                address,
                customer,
                zone);
        jdbc.update(
                "INSERT INTO branch_opening_hours SELECT ?,n,'00:00'::time,'23:59'::time FROM"
                        + " generate_series(1,7) n",
                branch);
        cart = first();
        browser.key = UUID.randomUUID().toString();
    }

    Map<String, Object> request() {
        return new HashMap<>(
                Map.of(
                        "cartId",
                        cart.get("id").asText(),
                        "cartVersion",
                        cart.get("version").asLong(),
                        "savedAddressId",
                        address,
                        "paymentMethod",
                        "CASH"));
    }

    UUID cartId() {
        return UUID.fromString(cart.get("id").asText());
    }

    Map<String, Object> approveQuote(Browser customerBrowser, Map<String, Object> input) throws Exception {
        var quote = body(customerBrowser.send("POST", "/checkout/quote", input), 200);
        input.put("quoteVersion", quote.get("version").asText());
        return input;
    }

    JsonNode checkout(int status) throws Exception {
        if ((status == 201 || status == 500) && approvedRequest == null)
            approvedRequest = approveQuote(browser, request());
        return body(browser.send("POST", "/checkout", approvedRequest == null ? request() : approvedRequest), status);
    }

    UUID promotion(String code, String type, String percentage, String fixed,
            String minimum, String maximum, Long totalLimit, Long customerLimit) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
INSERT INTO promotions(id,restaurant_id,code,name,discount_type,percentage_value,fixed_amount,
 minimum_merchandise_subtotal,maximum_discount,active,total_usage_limit,per_customer_usage_limit,
 created_at,updated_at) VALUES (?,?,?,?,?,?,?,?,?,true,?,?,now(),now())
""", id, restaurant, code, "Checkout promotion", type,
                percentage == null ? null : new BigDecimal(percentage),
                fixed == null ? null : new BigDecimal(fixed), new BigDecimal(minimum),
                maximum == null ? null : new BigDecimal(maximum), totalLimit, customerLimit);
        return id;
    }

    void intact() {
        assertThat(
                        jdbc.queryForObject(
                                "SELECT status FROM carts WHERE id=?", String.class, cartId()))
                .isEqualTo("ACTIVE");
        assertThat(
                        jdbc.queryForObject(
                                "SELECT count(*) FROM orders WHERE customer_id=?",
                                Integer.class,
                                customer))
                .isZero();
        assertThat(
                        jdbc.queryForObject(
                                "SELECT count(*) FROM checkout_receipts WHERE customer_id=?",
                                Integer.class,
                                customer))
                .isZero();
    }

    @Test
    void rejectsAnUnsupportedDeliveryModelWithoutConsumingTheCartOrKey() throws Exception {
        ready();
        jdbc.update("UPDATE branches SET delivery_model='RESTAURANT_DELIVERY' WHERE id=?", branch);
        assertThat(checkout(409).get("code").asText()).isEqualTo("DELIVERY_MODEL_UNAVAILABLE");
        intact();

        jdbc.update("UPDATE branches SET delivery_model='TAYYAR_DELIVERY' WHERE id=?", branch);
        checkout(201);
    }

    @Test
    void branchCannotSwitchAwayFromTayyarDeliveryUntilItsOrderCloses() throws Exception {
        ready();
        var order = checkout(201);
        var admin = login(accountRow("ADMIN"));
        String path = "/restaurants/" + restaurant + "/branches/" + branch;
        var current = body(admin.send("GET", path, null), 200);
        var profile = (tools.jackson.databind.node.ObjectNode) current.get("profile");
        profile.put("deliveryModel", "RESTAURANT_DELIVERY");
        var edit = Map.of("profile", profile, "version", current.get("version").asLong());

        body(admin.send("PUT", path, edit), 409);
        body(browser.send("POST", "/orders/" + order.get("orderId").asText() + "/cancel",
                Map.of("version", 0, "reason", "Cancelled by customer")), 200);
        assertThat(body(admin.send("PUT", path, edit), 200).get("profile").get("deliveryModel").asText())
                .isEqualTo("RESTAURANT_DELIVERY");
    }

    @Test
    void quoteReturnsCurrentCashTermsWithoutConsumingTheCart() throws Exception {
        ready();
        var before = body(browser.send("POST", "/checkout/quote", request()), 200);
        assertThat(before.get("merchandiseSubtotal").decimalValue()).isEqualByComparingTo("80");
        assertThat(before.get("finalTotal").decimalValue()).isEqualByComparingTo("100");
        assertThat(before.get("version").asText()).matches("[0-9a-f]{64}");
        jdbc.update("UPDATE branch_delivery_zones SET delivery_fee=25 WHERE id=?", rule);
        var after = body(browser.send("POST", "/checkout/quote", request()), 200);
        assertThat(after.get("finalTotal").decimalValue()).isEqualByComparingTo("105");
        assertThat(after.get("version").asText()).isNotEqualTo(before.get("version").asText());
        assertThat(jdbc.queryForObject("SELECT status FROM carts WHERE id=?", String.class, cartId()))
                .isEqualTo("ACTIVE");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM orders WHERE customer_id=?",
                Integer.class, customer)).isZero();
    }

    @Test
    void checkoutRequiresTheReviewedFeeAndDiscountAndReplaysCommittedTerms() throws Exception {
        ready();
        var id = promotion("REVIEW", "FIXED_AMOUNT", null, "10", "0", null, null, null);
        var input = request();
        input.put("promotionCode", "REVIEW");
        assertThat(body(browser.send("POST", "/checkout", input), 409).get("code").asText())
                .isEqualTo("QUOTE_CONFIRMATION_REQUIRED");
        approveQuote(browser, input);
        jdbc.update("UPDATE branch_delivery_zones SET delivery_fee=25 WHERE id=?", rule);
        jdbc.update("UPDATE promotions SET fixed_amount=15,version=version+1 WHERE id=?", id);
        assertThat(body(browser.send("POST", "/checkout", input), 409).get("code").asText())
                .isEqualTo("QUOTE_CONFIRMATION_REQUIRED");
        intact();

        input.remove("quoteVersion");
        approveQuote(browser, input);
        var committed = body(browser.send("POST", "/checkout", input), 201);
        assertThat(committed.get("deliveryFee").decimalValue()).isEqualByComparingTo("25");
        assertThat(committed.get("discountTotal").decimalValue()).isEqualByComparingTo("15");
        assertThat(committed.get("finalTotal").decimalValue()).isEqualByComparingTo("90");
        assertThat(body(browser.send("POST", "/checkout", input), 201)).isEqualTo(committed);
        input.put("quoteVersion", "0".repeat(64));
        assertThat(body(browser.send("POST", "/checkout", input), 409).get("code").asText())
                .isEqualTo("IDEMPOTENCY_MISMATCH");
    }

    @Test
    void validatesTheFinalAmountAfterDiscount() throws Exception {
        ready();
        jdbc.update("UPDATE menu_items SET base_price=9999999990.00 WHERE id=?", item);
        jdbc.update("UPDATE cart_items SET acknowledged_unit_price=9999999990.00 WHERE cart_id=?", cartId());
        promotion("CAP", "FIXED_AMOUNT", null, "20", "0", null, null, null);
        assertThat(body(browser.send("POST", "/checkout/quote", request()), 409).get("code").asText())
                .isEqualTo("TOTAL_OUT_OF_RANGE");
        var input = request();
        input.put("promotionCode", "CAP");
        approveQuote(browser, input);
        var placed = body(browser.send("POST", "/checkout", input), 201);
        assertThat(placed.get("finalTotal").decimalValue()).isEqualByComparingTo("9999999990.00");
    }

    @Test
    void cashCreatesAllSnapshotsHistoriesAndConsumesCart() throws Exception {
        ready();
        jdbc.update("UPDATE branch_delivery_zones SET delivery_fee=25 WHERE id=?", rule);
        var result = checkout(201);
        UUID order = UUID.fromString(result.get("orderId").asText());
        assertThat(result.get("orderStatus").asText()).isEqualTo("PLACED");
        assertThat(result.get("paymentStatus").asText()).isEqualTo("PENDING");
        assertThat(result.get("finalTotal").decimalValue()).isEqualByComparingTo("105");
        assertThat(result.get("discountTotal").decimalValue()).isEqualByComparingTo("0");
        assertThat(
                        jdbc.queryForObject(
                                "SELECT status FROM carts WHERE id=?", String.class, cartId()))
                .isEqualTo("CHECKED_OUT");
        assertThat(
                        jdbc.queryForObject(
                                "SELECT amount FROM payments WHERE order_id=?",
                                BigDecimal.class,
                                order))
                .isEqualByComparingTo("105");
        assertThat(
                        jdbc.queryForObject(
                                "SELECT count(*) FROM order_status_history WHERE order_id=? AND"
                                        + " actor_id=? AND new_status='PLACED'",
                                Integer.class,
                                order,
                                customer))
                .isEqualTo(1);
        assertThat(
                        jdbc.queryForObject(
                                "SELECT count(*) FROM payment_status_history h JOIN payments p ON"
                                        + " p.id=h.payment_id WHERE p.order_id=? AND"
                                        + " h.new_status='PENDING'",
                                Integer.class,
                                order))
                .isEqualTo(1);
        assertThat(
                        jdbc.queryForObject(
                                "SELECT purchased_name FROM order_items WHERE order_id=?",
                                String.class,
                                order))
                .isEqualTo("Chicken");
        jdbc.update("UPDATE menu_items SET name='Changed',base_price=90 WHERE id=?", item);
        jdbc.update("DELETE FROM customer_addresses WHERE id=?", address);
        assertThat(
                        jdbc.queryForObject(
                                "SELECT unit_price FROM order_items WHERE order_id=?",
                                BigDecimal.class,
                                order))
                .isEqualByComparingTo("80");
        assertThat(
                        jdbc.queryForObject(
                                "SELECT street FROM order_address_snapshots WHERE order_id=?",
                                String.class,
                                order))
                .isEqualTo("Original Street");
        body(browser.send("GET", "/cart", null), 204);
        orders.transition(
                order,
                0,
                com.tayyar.order.OrderStatus.ACCEPTED,
                com.tayyar.order.TransitionActor.system(),
                null);
        UUID payment =
                jdbc.queryForObject("SELECT id FROM payments WHERE order_id=?", UUID.class, order);
        paymentStore.transition(
                payment,
                0,
                com.tayyar.payment.PaymentStatus.PAID,
                com.tayyar.order.TransitionActor.system(),
                null);
        assertThat(checkout(201)).isEqualTo(result);
        assertThat(
                        jdbc.queryForObject(
                                "SELECT count(*) FROM orders WHERE customer_id=?",
                                Integer.class,
                                customer))
                .isEqualTo(1);
        assertThatThrownBy(() -> jdbc.update("DELETE FROM cart_items WHERE cart_id=?", cartId()))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        assertThatThrownBy(
                        () -> jdbc.update("UPDATE carts SET status='ACTIVE' WHERE id=?", cartId()))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    }

    @Test
    void promotedCheckoutDiscountsMerchandiseOnlyAndIsIdempotent() throws Exception {
        ready();
        UUID promotion = promotion("SAVE50", "FIXED_AMOUNT", null, "50", "60", null, 1L, 1L);
        var input = request(); input.put("promotionCode", "  save50  ");
        approveQuote(browser, input);
        var result = body(browser.send("POST", "/checkout", input), 201);
        UUID order = UUID.fromString(result.get("orderId").asText());
        assertThat(result.get("merchandiseSubtotal").decimalValue()).isEqualByComparingTo("80");
        assertThat(result.get("deliveryFee").decimalValue()).isEqualByComparingTo("20");
        assertThat(result.get("discountTotal").decimalValue()).isEqualByComparingTo("50");
        assertThat(result.get("finalTotal").decimalValue()).isEqualByComparingTo("50");
        assertThat(jdbc.queryForObject("SELECT amount FROM payments WHERE order_id=?",
                BigDecimal.class, order)).isEqualByComparingTo("50");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM promotion_redemptions WHERE promotion_id=?",
                Integer.class, promotion)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT code FROM order_promotion_snapshots WHERE order_id=?",
                String.class, order)).isEqualTo("SAVE50");
        var retried = body(browser.send("POST", "/checkout", input), 201);
        assertThat(retried.get("orderId").asText()).isEqualTo(order.toString());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM promotion_redemptions WHERE promotion_id=?",
                Integer.class, promotion)).isEqualTo(1);
        input.put("promotionCode", "OTHER99");
        body(browser.send("POST", "/checkout", input), 409);
        jdbc.update("UPDATE promotions SET name='Later edit',active=false WHERE id=?", promotion);
        assertThat(jdbc.queryForObject("SELECT name FROM order_promotion_snapshots WHERE order_id=?",
                String.class, order)).isEqualTo("Checkout promotion");
    }

    @Test
    void promotionEligibilityFailureLeavesCartActiveAndConsumesNoUsage() throws Exception {
        ready();
        UUID promotion = promotion("TOOHIGH", "PERCENTAGE", "20", null, "100", "10", 1L, 1L);
        var input = request(); input.put("promotionCode", "TOOHIGH");
        body(browser.send("POST", "/checkout", input), 409);
        intact();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM promotion_redemptions WHERE promotion_id=?",
                Integer.class, promotion)).isZero();
    }

    @Test
    void concurrentPromotedCheckoutsCannotExceedFinalUsageSlot() throws Exception {
        ready();
        UUID promotion = promotion("LASTSLOT", "PERCENTAGE", "25", null, "0", null, 1L, null);
        UUID secondCustomer = accountRow("CUSTOMER");
        UUID secondAddress = UUID.randomUUID(), secondCart = UUID.randomUUID();
        jdbc.update("""
INSERT INTO customer_addresses(id,user_id,label,street,building,city,country_code,delivery_zone_id,created_at,updated_at)
VALUES (?,?,'Home','Second Street','2','Cairo','EG',?,now(),now())
""", secondAddress, secondCustomer, zone);
        jdbc.update("""
INSERT INTO carts(id,customer_id,branch_id,restaurant_id,status,created_at,updated_at)
VALUES (?,?,?,?,'ACTIVE',now(),now())
""", secondCart, secondCustomer, branch, restaurant);
        jdbc.update("""
INSERT INTO cart_items(id,cart_id,menu_item_id,restaurant_id,quantity,acknowledged_unit_price,created_at,updated_at)
VALUES (?,?,?,?,1,80,now(),now())
""", UUID.randomUUID(), secondCart, item, restaurant);
        Browser secondBrowser = login(secondCustomer);
        secondBrowser.key = UUID.randomUUID().toString();
        var firstInput = request(); firstInput.put("promotionCode", "LASTSLOT");
        var secondInput = new HashMap<String,Object>();
        secondInput.put("cartId", secondCart); secondInput.put("cartVersion", 0);
        secondInput.put("savedAddressId", secondAddress); secondInput.put("paymentMethod", "CASH");
        secondInput.put("promotionCode", "LASTSLOT");
        approveQuote(browser, firstInput);
        approveQuote(secondBrowser, secondInput);
        var responses = race(
                () -> browser.send("POST", "/checkout", firstInput),
                () -> secondBrowser.send("POST", "/checkout", secondInput));
        assertThat(responses.stream().map(HttpResponse::statusCode).toList())
                .containsExactlyInAnyOrder(201, 409);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM promotion_redemptions WHERE promotion_id=?",
                Integer.class, promotion)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM carts WHERE id IN (?,?) AND status='ACTIVE'",
                Integer.class, cartId(), secondCart)).isEqualTo(1);
    }

    @Test
    void invalidAndStaleCartsDoNotCreateOrders() throws Exception {
        ready();
        var reviewed = approveQuote(browser, request());
        var input = request();
        input.put("cartId", UUID.randomUUID());
        body(browser.send("POST", "/checkout", input), 404);
        input = new HashMap<>(reviewed);
        input.put("cartVersion", 999);
        assertThat(body(browser.send("POST", "/checkout", input), 409).get("code").asText())
                .isEqualTo("STALE_CART");
        intact();
        jdbc.update("DELETE FROM cart_items WHERE cart_id=?", cartId());
        approvedRequest = reviewed;
        assertThat(checkout(409).get("code").asText()).isEqualTo("EMPTY_CART");
        intact();
        jdbc.update("UPDATE carts SET status='ABANDONED' WHERE id=?", cartId());
        assertThat(checkout(409).get("code").asText()).isEqualTo("STALE_CART");
    }

    @Test
    void priceChangesRequireExplicitVersionedReconfirmationAndRespectOverride() throws Exception {
        ready();
        jdbc.update("UPDATE menu_items SET base_price=90 WHERE id=?", item);
        assertThat(checkout(409).get("code").asText()).isEqualTo("PRICE_RECONFIRMATION_REQUIRED");
        intact();
        var confirm = Map.of("cartId", cartId(), "cartVersion", 0);
        cart = body(browser.send("POST", "/cart/reconfirm-prices", confirm), 200);
        assertThat(cart.get("items").get(0).get("acknowledgedUnitPrice").decimalValue())
                .isEqualByComparingTo("90");
        body(browser.send("POST", "/cart/reconfirm-prices", confirm), 409);
        jdbc.update(
                "INSERT INTO"
                    + " branch_menu_item_overrides(branch_id,item_id,restaurant_id,price,created_at,updated_at)"
                    + " VALUES (?,?,?,95,now(),now())",
                branch,
                item,
                restaurant);
        assertThat(checkout(409).get("code").asText()).isEqualTo("PRICE_RECONFIRMATION_REQUIRED");
        intact();
        cart =
                body(
                        browser.send(
                                "POST",
                                "/cart/reconfirm-prices",
                                Map.of(
                                        "cartId",
                                        cartId(),
                                        "cartVersion",
                                        cart.get("version").asLong())),
                        200);
        assertThat(checkout(201).get("merchandiseSubtotal").decimalValue())
                .isEqualByComparingTo("95");
    }

    @Test
    void allAvailabilityAndOperatingStatesBlockCheckout() throws Exception {
        ready();
        approvedRequest = approveQuote(browser, request());
        for (String table : List.of("restaurant_menus", "menu_categories", "menu_items")) {
            UUID id =
                    table.equals("restaurant_menus")
                            ? menu
                            : table.equals("menu_categories") ? category : item;
            jdbc.update("UPDATE " + table + " SET active=false WHERE id=?", id);
            assertThat(checkout(409).get("code").asText()).isEqualTo("ITEM_UNAVAILABLE");
            intact();
            jdbc.update("UPDATE " + table + " SET active=true WHERE id=?", id);
        }
        jdbc.update("UPDATE menu_items SET available=false WHERE id=?", item);
        assertThat(checkout(409).get("code").asText()).isEqualTo("ITEM_UNAVAILABLE");
        intact();
        jdbc.update("UPDATE menu_items SET available=true WHERE id=?", item);
        jdbc.update("UPDATE branches SET status='INACTIVE' WHERE id=?", branch);
        assertThat(checkout(409).get("code").asText()).isEqualTo("BRANCH_NOT_ACCEPTING");
        intact();
        jdbc.update("UPDATE branches SET status='ACTIVE',paused=true WHERE id=?", branch);
        assertThat(checkout(409).get("code").asText()).isEqualTo("BRANCH_NOT_ACCEPTING");
        intact();
        jdbc.update("UPDATE branches SET paused=false WHERE id=?", branch);
        jdbc.update("UPDATE restaurants SET status='SUSPENDED' WHERE id=?", restaurant);
        assertThat(checkout(409).get("code").asText()).isEqualTo("BRANCH_NOT_ACCEPTING");
        intact();
        jdbc.update("UPDATE restaurants SET status='ACTIVE' WHERE id=?", restaurant);
        jdbc.update("DELETE FROM branch_opening_hours WHERE branch_id=?", branch);
        assertThat(checkout(409).get("code").asText()).isEqualTo("BRANCH_NOT_ACCEPTING");
        intact();
    }

    @Test
    void ownedAddressAndActiveGeographyAndRuleAreRequired() throws Exception {
        ready();
        UUID own = address;
        address = UUID.randomUUID();
        checkout(404);
        address = own;
        UUID foreign = accountRow("CUSTOMER");
        UUID foreignAddress = UUID.randomUUID();
        jdbc.update(
                "INSERT INTO"
                    + " customer_addresses(id,user_id,label,street,building,city,country_code,delivery_zone_id,created_at,updated_at)"
                    + " VALUES (?,?,'Other','Private','1','Cairo','EG',?,now(),now())",
                foreignAddress,
                foreign,
                zone);
        address = foreignAddress;
        checkout(404);
        address = own;
        approvedRequest = approveQuote(browser, request());
        intact();
        jdbc.update("UPDATE customer_addresses SET delivery_zone_id=null WHERE id=?", address);
        assertThat(checkout(409).get("code").asText()).isEqualTo("ADDRESS_ZONE_REQUIRED");
        intact();
        jdbc.update("UPDATE customer_addresses SET delivery_zone_id=? WHERE id=?", zone, address);
        jdbc.update("UPDATE cities SET active=false WHERE id=?", city);
        assertThat(checkout(409).get("code").asText()).isEqualTo("NOT_SERVICEABLE");
        intact();
        jdbc.update("UPDATE cities SET active=true WHERE id=?", city);
        jdbc.update("UPDATE delivery_zones SET active=false WHERE id=?", zone);
        assertThat(checkout(409).get("code").asText()).isEqualTo("NOT_SERVICEABLE");
        intact();
        jdbc.update("UPDATE delivery_zones SET active=true WHERE id=?", zone);
        jdbc.update("UPDATE branch_delivery_zones SET enabled=false WHERE id=?", rule);
        assertThat(checkout(409).get("code").asText()).isEqualTo("NOT_SERVICEABLE");
        intact();
        jdbc.update("DELETE FROM branch_delivery_zones WHERE id=?", rule);
        assertThat(checkout(409).get("code").asText()).isEqualTo("NOT_SERVICEABLE");
        intact();
    }

    @Test
    void checkoutNormalizesLegacyBlankOptionalAddressFields() throws Exception {
        ready();
        jdbc.update("UPDATE customer_addresses SET apartment=?, instructions=?, postal_code=? WHERE id=?",
                "   ", "\t ", "", address);
        var receipt = checkout(201);
        var snapshot = jdbc.queryForMap(
                "SELECT apartment,instructions,postal_code,street FROM order_address_snapshots WHERE order_id=?",
                UUID.fromString(receipt.get("orderId").asText()));
        assertThat(snapshot).containsEntry("apartment", null).containsEntry("instructions", null)
                .containsEntry("postal_code", null).containsEntry("street", "Original Street");
        assertThat(checkout(201)).isEqualTo(receipt);
    }

    @Test
    void quoteAndPurchaseRejectInvalidLegacyRequiredAddressBeforeAnyWrite() throws Exception {
        ready();
        var reviewed = approveQuote(browser, request());
        jdbc.update("UPDATE customer_addresses SET street=? WHERE id=?", "\t", address);
        assertThat(body(browser.send("POST", "/checkout/quote", request()), 409).get("code").asText())
                .isEqualTo("INVALID_SAVED_ADDRESS");
        assertThat(body(browser.send("POST", "/checkout", reviewed), 409).get("code").asText())
                .isEqualTo("INVALID_SAVED_ADDRESS");
        intact();
    }

    @Test
    void minimumExcludesDeliveryAndUnsupportedCardDoesNotCreatePayment() throws Exception {
        ready();
        var card = request();
        card.put("paymentMethod", "CARD");
        assertThat(body(browser.send("POST", "/checkout", card), 409).get("code").asText())
                .isEqualTo("PAYMENT_METHOD_UNAVAILABLE");
        var reviewed = approveQuote(browser, request());
        jdbc.update(
                "UPDATE branch_delivery_zones SET minimum_order=90,delivery_fee=100 WHERE id=?",
                rule);
        approvedRequest = reviewed;
        assertThat(checkout(409).get("code").asText()).isEqualTo("MINIMUM_ORDER_NOT_MET");
        intact();
        jdbc.update("UPDATE branch_delivery_zones SET minimum_order=80 WHERE id=?", rule);
        approvedRequest = approveQuote(browser, request());
        assertThat(checkout(201).get("finalTotal").decimalValue()).isEqualByComparingTo("180");
    }

    @Test
    void keyValidationMassAssignmentAndMismatch() throws Exception {
        ready();
        for (String invalid : List.of("", "short", "x".repeat(129), "invalid key with spaces")) {
            browser.key = invalid;
            checkout(400);
            intact();
        }
        browser.key = null;
        checkout(400);
        browser.key = UUID.randomUUID().toString();
        for (String field :
                List.of(
                        "customerId",
                        "restaurantId",
                        "branchId",
                        "unitPrice",
                        "deliveryFee",
                        "finalTotal",
                        "orderStatus",
                        "paymentStatus",
                        "zoneId")) {
            var forged = request();
            forged.put(field, "injected");
            body(browser.send("POST", "/checkout", forged), 400);
            intact();
        }
        checkout(201);
        var changed = request();
        changed.put("savedAddressId", UUID.randomUUID());
        body(browser.send("POST", "/checkout", changed), 409);
        changed = request();
        changed.put("cartVersion", 1);
        body(browser.send("POST", "/checkout", changed), 409);
        changed = request();
        changed.put("paymentMethod", "CARD");
        body(browser.send("POST", "/checkout", changed), 409);
    }

    @Test
    void authenticationRolesCsrfAndSuspensionAreEnforced() throws Exception {
        ready();
        var anonymous = new Browser();
        anonymous.csrf();
        anonymous.key = browser.key;
        body(anonymous.send("POST", "/checkout", request()), 401);
        for (String role : List.of("ADMIN", "RESTAURANT_OWNER", "RESTAURANT_STAFF", "DRIVER")) {
            var other = login(accountRow(role));
            other.key = browser.key;
            body(other.send("POST", "/checkout", request()), 403);
            body(
                    other.send(
                            "POST",
                            "/cart/reconfirm-prices",
                            Map.of("cartId", cartId(), "cartVersion", 0)),
                    403);
        }
        String token = browser.token;
        browser.token = null;
        checkout(403);
        browser.token = token;
        var stranger = login(accountRow("CUSTOMER"));
        stranger.key = browser.key;
        body(stranger.send("POST", "/checkout", request()), 404);
        jdbc.update("UPDATE users SET status='SUSPENDED' WHERE id=?", customer);
        int status = browser.send("POST", "/checkout", request()).statusCode();
        assertThat(status).isIn(401, 403);
        intact();
    }

    @Test
    void failuresAtEveryWriteStageRollBackAndAllowSameKeyRetry() throws Exception {
        ready();
        for (String stage : List.of("order", "items", "address", "payment", "cart")) {
            if (stage.equals("order"))
                doAnswer(
                                inv -> {
                                    inv.callRealMethod();
                                    throw new IllegalStateException("injected");
                                })
                        .when(orderStore)
                        .create(any(), any(), any(), any());
            if (stage.equals("items"))
                doAnswer(
                                inv -> {
                                    inv.callRealMethod();
                                    throw new IllegalStateException("injected");
                                })
                        .when(orderStore)
                        .items(any(), any(), anyList(), any());
            if (stage.equals("address"))
                doAnswer(
                                inv -> {
                                    inv.callRealMethod();
                                    throw new IllegalStateException("injected");
                                })
                        .when(orderStore)
                        .address(any(), any(), any());
            if (stage.equals("payment"))
                doAnswer(
                                inv -> {
                                    inv.callRealMethod();
                                    throw new IllegalStateException("injected");
                                })
                        .when(paymentStore)
                        .create(any(), any());
            if (stage.equals("cart"))
                doAnswer(
                                inv -> {
                                    inv.callRealMethod();
                                    throw new IllegalStateException("injected");
                                })
                        .when(store)
                        .consume(any(), anyLong(), any());
            checkout(500);
            intact();
            assertThat(
                            jdbc.queryForObject(
                                    "SELECT count(*) FROM payments p JOIN orders o ON"
                                            + " o.id=p.order_id WHERE o.customer_id=?",
                                    Integer.class,
                                    customer))
                    .isZero();
            reset(orderStore, paymentStore, store);
        }
        checkout(201);
    }

    @Test
    void concurrentIdenticalKeysReturnSameOrder() throws Exception {
        ready();
        var approved = approveQuote(browser, request());
        var other = new Browser();
        other.cookie = browser.cookie;
        other.token = browser.token;
        other.key = browser.key;
        var results =
                race(
                        () -> browser.send("POST", "/checkout", approved),
                        () -> other.send("POST", "/checkout", approved));
        var first = body(results.get(0), 201);
        assertThat(body(results.get(1), 201)).isEqualTo(first);
        assertThat(
                        jdbc.queryForObject(
                                "SELECT count(*) FROM orders WHERE customer_id=?",
                                Integer.class,
                                customer))
                .isEqualTo(1);
    }

    @Test
    void concurrentDifferentKeysConsumeCartOnlyOnce() throws Exception {
        ready();
        var approved = approveQuote(browser, request());
        var other = new Browser();
        other.cookie = browser.cookie;
        other.token = browser.token;
        other.key = UUID.randomUUID().toString();
        var results =
                race(
                        () -> browser.send("POST", "/checkout", approved),
                        () -> other.send("POST", "/checkout", approved));
        assertThat(results.stream().map(HttpResponse::statusCode).toList())
                .containsExactlyInAnyOrder(201, 409);
        assertThat(
                        jdbc.queryForObject(
                                "SELECT count(*) FROM orders WHERE customer_id=?",
                                Integer.class,
                                customer))
                .isEqualTo(1);
    }

    @Test
    void quantityMutationRacingCheckoutHasOneWinner() throws Exception {
        ready();
        var approved = approveQuote(browser, request());
        String line = cart.get("items").get(0).get("id").asText();
        var change = Map.of("quantity", 2, "cartId", cartId(), "cartVersion", 0, "itemVersion", 0);
        var results =
                race(
                        () -> browser.send("POST", "/checkout", approved),
                        () -> browser.send("PATCH", "/cart/items/" + line, change));
        if (results.get(0).statusCode() == 201)
            assertThat(results.get(1).statusCode()).isIn(404, 409);
        else {
            assertThat(results.get(0).statusCode()).isEqualTo(409);
            assertThat(results.get(1).statusCode()).isEqualTo(200);
            intact();
        }
    }

    @Test
    void replacementRacingCheckoutHasOneWinner() throws Exception {
        ready();
        var approved = approveQuote(browser, request());
        UUID otherBranch = branch(restaurant, "Other");
        var replace =
                Map.of(
                        "branchId",
                        otherBranch,
                        "menuItemId",
                        item,
                        "quantity",
                        1,
                        "cartId",
                        cartId(),
                        "cartVersion",
                        0);
        var results =
                race(
                        () -> browser.send("POST", "/checkout", approved),
                        () -> browser.send("POST", "/cart/replace", replace));
        if (results.get(0).statusCode() == 201)
            assertThat(results.get(1).statusCode()).isIn(404, 409);
        else {
            assertThat(results.get(0).statusCode()).isEqualTo(409);
            assertThat(results.get(1).statusCode()).isEqualTo(201);
        }
        assertThat(
                        jdbc.queryForObject(
                                "SELECT count(*) FROM orders WHERE customer_id=?",
                                Integer.class,
                                customer))
                .isLessThanOrEqualTo(1);
    }

    List<HttpResponse<String>> race(
            Callable<HttpResponse<String>> first, Callable<HttpResponse<String>> second)
            throws Exception {
        var start = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var a =
                    pool.submit(
                            () -> {
                                start.await();
                                return first.call();
                            });
            var b =
                    pool.submit(
                            () -> {
                                start.await();
                                return second.call();
                            });
            start.countDown();
            return List.of(a.get(25, TimeUnit.SECONDS), b.get(25, TimeUnit.SECONDS));
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void concurrentConfigurationWritersCannotChangeLockedPurchaseInputs() throws Exception {
        ready();
        var approved = approveQuote(browser, request());
        var locked = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        doAnswer(
                        inv -> {
                            Object consumed = inv.callRealMethod();
                            locked.countDown();
                            if (!release.await(10, TimeUnit.SECONDS))
                                throw new IllegalStateException("timeout");
                            return consumed;
                        })
                .when(store)
                .consume(any(), anyLong(), any());
        var pool = Executors.newFixedThreadPool(4);
        try {
            var checkout = pool.submit(() -> browser.send("POST", "/checkout", approved));
            assertThat(locked.await(10, TimeUnit.SECONDS)).isTrue();
            var price =
                    pool.submit(
                            () ->
                                    jdbc.update(
                                            "UPDATE menu_items SET base_price=99 WHERE id=?",
                                            item));
            var availability =
                    pool.submit(
                            () ->
                                    jdbc.update(
                                            "UPDATE menu_categories SET active=false WHERE id=?",
                                            category));
            var fee =
                    pool.submit(
                            () ->
                                    jdbc.update(
                                            "UPDATE branch_delivery_zones SET delivery_fee=99 WHERE"
                                                    + " id=?",
                                            rule));
            assertThatThrownBy(() -> price.get(150, TimeUnit.MILLISECONDS))
                    .isInstanceOf(TimeoutException.class);
            assertThatThrownBy(() -> availability.get(150, TimeUnit.MILLISECONDS))
                    .isInstanceOf(TimeoutException.class);
            assertThatThrownBy(() -> fee.get(150, TimeUnit.MILLISECONDS))
                    .isInstanceOf(TimeoutException.class);
            release.countDown();
            assertThat(
                            body(checkout.get(15, TimeUnit.SECONDS), 201)
                                    .get("finalTotal")
                                    .decimalValue())
                    .isEqualByComparingTo("100");
            assertThat(price.get(10, TimeUnit.SECONDS)).isEqualTo(1);
            assertThat(availability.get(10, TimeUnit.SECONDS)).isEqualTo(1);
            assertThat(fee.get(10, TimeUnit.SECONDS)).isEqualTo(1);
        } finally {
            release.countDown();
            pool.shutdownNow();
            reset(store);
        }
    }

    @Test
    void previewReadsCommittedPromotionWhilePurchaseWaitsAndRechecks() throws Exception {
        ready();
        UUID promotion = promotion("PROVISIONAL", "FIXED_AMOUNT", null, "10", "0", null, 1L, null);
        var input = request();
        input.put("promotionCode", "PROVISIONAL");
        var written = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var editor = pool.submit(() -> new TransactionTemplate(transactions).executeWithoutResult(status -> {
                jdbc.update("UPDATE promotions SET fixed_amount=15,version=version+1 WHERE id=?", promotion);
                written.countDown();
                try {
                    if (!release.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Promotion editor timed out");
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(ex);
                }
            }));
            assertThat(written.await(5, TimeUnit.SECONDS)).isTrue();
            var preview = body(pool.submit(() -> browser.send("POST", "/checkout/quote", input))
                    .get(3, TimeUnit.SECONDS), 200);
            assertThat(preview.get("discountTotal").decimalValue()).isEqualByComparingTo("10");
            input.put("quoteVersion", preview.get("version").asText());
            var purchase = pool.submit(() -> browser.send("POST", "/checkout", input));
            assertThatThrownBy(() -> purchase.get(200, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
            release.countDown();
            editor.get(5, TimeUnit.SECONDS);
            assertThat(body(purchase.get(5, TimeUnit.SECONDS), 409).get("code").asText())
                    .isEqualTo("QUOTE_CONFIRMATION_REQUIRED");
            assertThat(jdbc.queryForObject("SELECT count(*) FROM promotion_redemptions WHERE promotion_id=?",
                    Integer.class, promotion)).isZero();
            intact();
        } finally {
            release.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    void checkoutRateLimitIsPerAuthenticatedCustomerAndSafe() throws Exception {
        ready();
        String raw = "checkout-user:" + customer;
        String key = java.util.HexFormat.of().formatHex(
                java.security.MessageDigest.getInstance("SHA-256")
                        .digest(raw.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        jdbc.update("INSERT INTO auth_rate_limits(key_hash,window_started,attempts) VALUES (?,now(),20)",
                key);
        var response = browser.send("POST", "/checkout", request());
        assertThat(response.statusCode()).isEqualTo(429);
        assertThat(response.headers().firstValue("Retry-After")).contains("900");
        assertThat(response.body()).contains("RATE_LIMITED")
                .doesNotContain(customer.toString(), browser.key);
        intact();
    }

    @Test
    void concurrencyRecoveryMatchesTheCheckoutOperation() throws Exception {
        ready();
        doThrow(new ConcurrencyFailureException("private SQL details")).when(store).lockCustomer(customer);

        var quote = body(browser.send("POST", "/checkout/quote", request()), 409);
        assertThat(quote.get("code").asText()).isEqualTo("CONCURRENT_CHANGE");
        assertThat(quote.get("message").asText()).contains("new quote").doesNotContain("idempotency key");
        var purchase = body(browser.send("POST", "/checkout", request()), 409);
        assertThat(purchase.get("code").asText()).isEqualTo("CONCURRENT_CHANGE");
        assertThat(purchase.get("message").asText()).contains("same idempotency key");
    }

    @Test
    void oldReceiptStillReplaysAfterCancellationAndCannotPurchaseANewCart() throws Exception {
        ready();
        var original = approveQuote(browser, request());
        var key = browser.key;
        var receipt = body(browser.send("POST", "/checkout", original), 201);
        var order = receipt.get("orderId").asText();
        body(browser.send("POST", "/orders/" + order + "/cancel",
                Map.of("version", 0, "reason", "Synthetic cancellation")), 200);

        // Advance well past every proposed online retention period and establish a fresh login.
        doReturn(Instant.parse("2034-09-11T09:00:00Z")).when(clock).instant();
        browser = login(customer);
        browser.key = key;
        assertThat(body(browser.send("POST", "/checkout", original), 201)).isEqualTo(receipt);

        cart = first();
        var newCart = approveQuote(browser, request());
        assertThat(body(browser.send("POST", "/checkout", newCart), 409).get("code").asText())
                .isEqualTo("IDEMPOTENCY_MISMATCH");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM orders WHERE customer_id=?", Integer.class, customer))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM checkout_receipts WHERE customer_id=? AND idempotency_key=?",
                Integer.class, customer, key)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT status FROM carts WHERE id=?", String.class, cartId())).isEqualTo("ACTIVE");
        assertThat(jdbc.queryForObject("SELECT status FROM payments WHERE order_id=?", String.class, UUID.fromString(order)))
                .isEqualTo("VOIDED");
    }

    @Test
    void committedReceiptIsRecoverableAtPurchaseQuotaAndLookupRemainsBounded() throws Exception {
        ready();
        var reviewed = approveQuote(browser, request());
        var purchaseBucket = throttleBucket("checkout-user:" + customer);
        saturate(purchaseBucket, 19);
        var committed = body(browser.send("POST", "/checkout", reviewed), 201);
        assertThat(body(browser.send("POST", "/checkout", reviewed), 201)).isEqualTo(committed);

        var different = new HashMap<>(reviewed);
        different.put("savedAddressId", UUID.randomUUID());
        assertThat(body(browser.send("POST", "/checkout", different), 409).get("code").asText())
                .isEqualTo("IDEMPOTENCY_MISMATCH");
        assertThat(jdbc.queryForObject("SELECT attempts FROM auth_rate_limits WHERE key_hash=?",
                Integer.class, purchaseBucket)).isEqualTo(20);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM orders WHERE customer_id=?",
                Integer.class, customer)).isEqualTo(1);

        String committedKey = browser.key;
        browser.key = UUID.randomUUID().toString();
        body(browser.send("POST", "/checkout", reviewed), 429);
        browser.key = committedKey;

        saturate(throttleBucket("checkout-receipt-user:" + customer), 120);
        var capped = browser.send("POST", "/checkout", reviewed);
        body(capped, 429);
        assertThat(capped.headers().firstValue("Retry-After")).contains("900");
    }

    private String throttleBucket(String scope) throws Exception {
        return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                .digest(scope.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }

    private void saturate(String key, int attempts) {
        jdbc.update("""
                INSERT INTO auth_rate_limits(key_hash,window_started,attempts) VALUES (?,now(),?)
                ON CONFLICT (key_hash) DO UPDATE SET attempts=EXCLUDED.attempts
                """, key, attempts);
    }

    @Test
    void checkoutWaitsForEarlierConfigurationWritersAndRevalidatesCommittedValues()
            throws Exception {
        ready();
        for (String field : List.of("price", "availability", "serviceability")) {
            var reviewed = approveQuote(browser, request());
            var written = new CountDownLatch(1);
            var release = new CountDownLatch(1);
            var pool = Executors.newFixedThreadPool(2);
            try {
                var writer =
                        pool.submit(
                                () ->
                                        new TransactionTemplate(transactions)
                                                .executeWithoutResult(
                                                        status -> {
                                                            if (field.equals("price"))
                                                                jdbc.update(
                                                                        "UPDATE menu_items SET"
                                                                            + " base_price=99 WHERE"
                                                                            + " id=?",
                                                                        item);
                                                            if (field.equals("availability"))
                                                                jdbc.update(
                                                                        "UPDATE menu_categories SET"
                                                                            + " active=false WHERE"
                                                                            + " id=?",
                                                                        category);
                                                            if (field.equals("serviceability"))
                                                                jdbc.update(
                                                                        "UPDATE"
                                                                            + " branch_delivery_zones"
                                                                            + " SET enabled=false"
                                                                            + " WHERE id=?",
                                                                        rule);
                                                            written.countDown();
                                                            try {
                                                                if (!release.await(
                                                                        10, TimeUnit.SECONDS))
                                                                    throw new IllegalStateException(
                                                                            "timeout");
                                                            } catch (InterruptedException ex) {
                                                                Thread.currentThread().interrupt();
                                                                throw new IllegalStateException(ex);
                                                            }
                                                        }));
                assertThat(written.await(10, TimeUnit.SECONDS)).isTrue();
                var pending = pool.submit(() -> browser.send("POST", "/checkout", reviewed));
                assertThatThrownBy(() -> pending.get(150, TimeUnit.MILLISECONDS))
                        .isInstanceOf(TimeoutException.class);
                release.countDown();
                writer.get(10, TimeUnit.SECONDS);
                String expectedCode = switch (field) {
                    case "price" -> "PRICE_RECONFIRMATION_REQUIRED";
                    case "availability" -> "ITEM_UNAVAILABLE";
                    case "serviceability" -> "NOT_SERVICEABLE";
                    default -> throw new AssertionError("Unexpected writer " + field);
                };
                assertThat(body(pending.get(15, TimeUnit.SECONDS), 409).get("code").asText())
                        .isEqualTo(expectedCode);
                intact();
            } finally {
                release.countDown();
                pool.shutdownNow();
            }
            jdbc.update("UPDATE menu_items SET base_price=80 WHERE id=?", item);
            jdbc.update("UPDATE menu_categories SET active=true WHERE id=?", category);
            jdbc.update("UPDATE branch_delivery_zones SET enabled=true WHERE id=?", rule);
        }
    }
}
