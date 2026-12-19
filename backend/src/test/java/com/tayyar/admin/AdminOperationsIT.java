package com.tayyar.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;

import com.tayyar.promotion.PromotionEvaluator;
import com.tayyar.promotion.PromotionStore;

import com.tayyar.support.PostgresIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.AopTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"tayyar.identity.login-limit=1000", "tayyar.identity.csrf-limit=1000"})
class AdminOperationsIT extends PostgresIntegrationTest {
    static final String PASSWORD = "Admin operations password!";

    @Value("${local.server.port}") int port;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder passwords;
    @Autowired PlatformTransactionManager transactions;
    @Autowired PromotionStore promotions;
    @MockitoSpyBean PromotionEvaluator promotionEvaluator;
    final HttpClient http = HttpClient.newHttpClient();

    UUID admin, customer, target, owner, restaurant, branch, order, driver, assignment;
    Browser adminBrowser, customerBrowser, targetBrowser;

    final class Browser {
        String cookie;
        String csrf;

        HttpResponse<String> send(String method, String path, Object body) throws Exception {
            var builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1" + path))
                    .timeout(Duration.ofSeconds(15));
            if (cookie != null) builder.header("Cookie", cookie);
            if (csrf != null) builder.header("X-CSRF-TOKEN", csrf);
            if (body != null) builder.header("Content-Type", "application/json");
            var response = http.send(builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                    : HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body))).build(),
                    HttpResponse.BodyHandlers.ofString());
            for (String value : response.headers().allValues("Set-Cookie"))
                if (value.startsWith("SESSION=")) cookie = value.substring(0, value.indexOf(';'));
            return response;
        }

        void csrf() throws Exception {
            var response = send("GET", "/auth/csrf", null);
            assertThat(response.statusCode()).isEqualTo(200);
            csrf = json.readTree(response.body()).get("token").asText();
        }
    }

    @BeforeEach
    void fixture() throws Exception {
        admin = account("ADMIN");
        customer = account("CUSTOMER");
        target = account("CUSTOMER");
        owner = account("RESTAURANT_OWNER");
        driver = account("DRIVER");
        createOperationsFixture();
        adminBrowser = login(admin);
        customerBrowser = login(customer);
        targetBrowser = login(target);
    }

    UUID account(String... roles) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO users(id,full_name,email,phone,password_hash,status,created_at,updated_at)" +
                        " VALUES (?,'Admin Test User',?,NULL,?,'ACTIVE',now(),now())",
                id, id + "@example.com", passwords.encode(PASSWORD));
        for (String role : roles) jdbc.update("INSERT INTO user_roles(user_id,role_name) VALUES (?,?)", id, role);
        return id;
    }

    @Test
    void keepsRestaurantOverviewAvailableAndAllBranchesReachableAtThePreviewLimit() throws Exception {
        String overviewPath = "/admin/restaurants/" + restaurant;
        String branchPath = "/restaurants/" + restaurant + "/branches";
        addBranches(1, 99);
        var atLimit = body(adminBrowser.send("GET", overviewPath, null), 200);
        assertThat(atLimit.get("branches").size()).isEqualTo(100);
        assertThat(atLimit.get("branchesTruncated").asBoolean()).isFalse();
        assertThat(body(adminBrowser.send("GET", branchPath + "?page=1&size=100", null), 200)
                .get("items").size()).isZero();

        addBranches(100, 100);
        var overflow = body(adminBrowser.send("GET", overviewPath, null), 200);
        assertThat(overflow.get("branches").size()).isEqualTo(100);
        assertThat(overflow.get("branchesTruncated").asBoolean()).isTrue();
        assertThat(overflow.get("branches").get(0).get("name").asText()).isEqualTo("Fixture Branch 100");

        var first = body(adminBrowser.send("GET", branchPath + "?page=0&size=100", null), 200);
        assertThat(first.get("total").asLong()).isEqualTo(101);
        assertThat(first.get("items").size()).isEqualTo(100);
        for (int i = 0; i < 100; i++) {
            assertThat(first.get("items").get(i).get("id").asText())
                    .isEqualTo(overflow.get("branches").get(i).get("id").asText());
        }
        var second = body(adminBrowser.send("GET", branchPath + "?page=1&size=100", null), 200);
        assertThat(second.get("items").size()).isEqualTo(1);
        assertThat(second.get("items").get(0).get("id").asText()).isEqualTo(branch.toString());
        assertThat(customerBrowser.send("GET", overviewPath, null).statusCode()).isEqualTo(403);
        assertThat(customerBrowser.send("GET", branchPath, null).statusCode()).isEqualTo(403);
    }

    private void addBranches(int first, int last) {
        jdbc.update("""
                INSERT INTO branches(id,restaurant_id,name,address_line1,city,country_code,timezone,
                    delivery_model,status,created_at,updated_at)
                SELECT gen_random_uuid(), ?, 'Fixture Branch ' || n, 'Street', 'Cairo', 'EG', 'Africa/Cairo',
                    'TAYYAR_DELIVERY', 'ACTIVE', now() + n * interval '1 second', now()
                FROM generate_series(?, ?) AS n
                """, restaurant, first, last);
    }

    void createOperationsFixture() {
        UUID application = UUID.randomUUID();
        restaurant = UUID.randomUUID(); branch = UUID.randomUUID(); order = UUID.randomUUID(); assignment = UUID.randomUUID();
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            jdbc.update("INSERT INTO restaurant_applications(id,applicant_id,status,current_revision,created_at,updated_at)" +
                    " VALUES (?,?,'APPROVED',1,now(),now())", application, owner);
            jdbc.update("INSERT INTO application_submissions VALUES (?,1,'Admin Restaurant','Admin fixture',now())", application);
            jdbc.update("INSERT INTO restaurants(id,application_id,name,description,status,created_at,updated_at)" +
                    " VALUES (?,?,'Admin Restaurant','Operational summary','ACTIVE',now(),now())", restaurant, application);
            jdbc.update("INSERT INTO restaurant_memberships VALUES (?,?,'OWNER',now())", restaurant, owner);
        });
        jdbc.update("INSERT INTO branches(id,restaurant_id,name,address_line1,city,country_code,timezone,delivery_model,status,created_at,updated_at)" +
                " VALUES (?,?,'Admin Branch','Street','Cairo','EG','Africa/Cairo','TAYYAR_DELIVERY','ACTIVE',now(),now())", branch, restaurant);
        jdbc.update("INSERT INTO orders(id,customer_id,restaurant_id,branch_id,status,currency,merchandise_subtotal,delivery_fee,discount_total,final_total,created_at,updated_at)" +
                " VALUES (?,?,?,?,'READY_FOR_PICKUP','EGP',100,10,0,110,now(),now())", order, customer, restaurant, branch);
        jdbc.update("INSERT INTO order_address_snapshots(order_id,street,building,city,country_code,created_at)" +
                " VALUES (?,'Customer Street','10','Cairo','EG',now())", order);
        jdbc.update("INSERT INTO order_status_history(id,order_id,new_status,actor_kind,reason,occurred_at)" +
                " VALUES (?,?,'READY_FOR_PICKUP','SYSTEM','Fixture',now())", UUID.randomUUID(), order);
        jdbc.update("INSERT INTO payments(id,order_id,method,status,amount,currency,created_at,updated_at)" +
                " VALUES (?,?,'CASH','PENDING',110,'EGP',now(),now())", UUID.randomUUID(), order);
        jdbc.update("INSERT INTO driver_profiles(user_id,state,created_at,updated_at) VALUES (?,'BUSY',now(),now())", driver);
        jdbc.update("INSERT INTO delivery_assignments(id,order_id,driver_id,status,assigned_by,assigned_at)" +
                " VALUES (?,?,?,'ACTIVE',?,now())", assignment, order, driver, admin);
    }

    Browser login(UUID id) throws Exception {
        Browser browser = new Browser(); browser.csrf();
        assertThat(browser.send("POST", "/auth/session", Map.of("email", id + "@example.com", "password", PASSWORD)).statusCode()).isEqualTo(204);
        browser.csrf(); return browser;
    }

    JsonNode body(HttpResponse<String> response, int status) throws Exception {
        assertThat(response.statusCode()).isEqualTo(status);
        return response.body().isBlank() ? json.createObjectNode() : json.readTree(response.body());
    }

    @Test
    void userAdministrationIsBoundedSafeAuditedAndInvalidatesSessions() throws Exception {
        JsonNode page = body(adminBrowser.send("GET", "/admin/users?status=ACTIVE&role=CUSTOMER&size=20", null), 200);
        assertThat(page.get("items").size()).isGreaterThanOrEqualTo(2);
        String serialized = page.toString();
        assertThat(serialized).doesNotContain("password", "authVersion", "session", "phone");
        body(customerBrowser.send("GET", "/admin/users", null), 403);

        body(adminBrowser.send("POST", "/admin/users/" + target + "/suspension", Map.of("reason", "Support-verified abuse response")), 200);
        assertThat(targetBrowser.send("GET", "/notifications", null).statusCode()).isIn(401, 403);
        JsonNode audit = body(adminBrowser.send("GET", "/admin/audit-log?targetId=" + target, null), 200);
        assertThat(audit.get("total").asLong()).isEqualTo(1);
        assertThat(audit.at("/items/0/actorId").asText()).isEqualTo(admin.toString());
        assertThat(audit.at("/items/0/actionType").asText()).isEqualTo("ACCOUNT_SUSPENDED");

        body(adminBrowser.send("POST", "/admin/users/" + target + "/reactivation", Map.of("reason", "Support review completed")), 200);
        assertThat(body(adminBrowser.send("GET", "/admin/users/" + target, null), 200).get("status").asText()).isEqualTo("ACTIVE");
        body(adminBrowser.send("POST", "/admin/users/" + target + "/reactivation", Map.of("reason", "stale retry")), 409);
        assertThat(body(adminBrowser.send("GET", "/admin/audit-log?targetId=" + target, null), 200).get("total").asLong()).isEqualTo(2);
    }

    @Test
    void unsafeSuspensionsAndGenericMutationsAreRejected() throws Exception {
        body(adminBrowser.send("POST", "/admin/users/" + driver + "/suspension", Map.of("reason", "Driver investigation")), 409);
        body(adminBrowser.send("POST", "/admin/users/" + customer + "/suspension", Map.of("reason", "Customer investigation")), 409);
        body(adminBrowser.send("POST", "/admin/users/" + owner + "/suspension", Map.of("reason", "Owner investigation")), 409);
        body(adminBrowser.send("POST", "/admin/users/" + admin + "/suspension", Map.of("reason", "self")), 409);
        assertThat(adminBrowser.send("PATCH", "/admin/users/" + target + "/roles", Map.of("roles", "ADMIN")).statusCode()).isIn(404,405);
        assertThat(adminBrowser.send("POST", "/admin/orders/" + order + "/status", Map.of("status", "DELIVERED")).statusCode()).isIn(404,405);
    }

    @Test
    void suspendedDriverIsNotProvisionedAgainOrAddedToHistory() throws Exception {
        UUID candidate = account("DRIVER");
        var request = Map.of("userId", candidate);
        body(adminBrowser.send("POST", "/admin/drivers", request), 200);
        body(adminBrowser.send("POST", "/admin/drivers", request), 409);
        body(adminBrowser.send("POST", "/admin/drivers", Map.of("userId", customer)), 404);
        body(adminBrowser.send("POST", "/admin/users/" + candidate + "/suspension",
                Map.of("reason", "Driver account was suspended during support review")), 200);

        assertThat(body(adminBrowser.send("POST", "/admin/drivers", request), 404)
                .at("/code").asText()).isEqualTo("DELIVERY_NOT_FOUND");
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM driver_state_history WHERE driver_id=? AND reason='Driver profile provisioned'
                """, Integer.class, candidate)).isEqualTo(1);
    }

    @Test
    void supportAndOversightReadsUseSafeJoinedProjections() throws Exception {
        JsonNode restaurantView = body(adminBrowser.send("GET", "/admin/restaurants/" + restaurant, null), 200);
        assertThat(restaurantView.get("branches").size()).isEqualTo(1);
        assertThat(body(adminBrowser.send("GET", "/admin/restaurants?status=ACTIVE", null), 200).get("total").asLong()).isGreaterThan(0);

        JsonNode orderView = body(adminBrowser.send("GET", "/admin/orders/" + order, null), 200);
        assertThat(orderView.at("/order/version").asLong()).isZero();
        assertThat(orderView.at("/order/payment/status").asText()).isEqualTo("PENDING");
        assertThat(orderView.at("/order/payment/cashCollectibleAmount").decimalValue())
                .isEqualByComparingTo(orderView.at("/order/payment/amount").decimalValue());
        assertThat(orderView.at("/order/assignment/driverId").asText()).isEqualTo(driver.toString());
        assertThat(orderView.at("/deliveryAddress/street").asText()).isEqualTo("Customer Street");
        assertThat(orderView.toString()).doesNotContain("providerPaymentReference", "password", "session");
        JsonNode orderPage = body(adminBrowser.send("GET", "/admin/orders?status=READY_FOR_PICKUP&restaurantId=" + restaurant, null), 200);
        assertThat(orderPage.get("total").asLong()).isEqualTo(1);
        assertThat(orderPage.at("/items/0/version").asLong()).isZero();

        JsonNode drivers = body(adminBrowser.send("GET", "/admin/drivers?state=BUSY", null), 200);
        JsonNode busyDriver = java.util.stream.StreamSupport.stream(drivers.get("items").spliterator(), false)
                .filter(item -> item.get("driverId").asText().equals(driver.toString()))
                .findFirst().orElseThrow();
        assertThat(busyDriver.at("/activeAssignment/assignmentId").asText()).isEqualTo(assignment.toString());
        assertThat(busyDriver.at("/activeAssignment/orderId").asText()).isEqualTo(order.toString());
        assertThat(busyDriver.at("/activeAssignment/driverId").asText()).isEqualTo(order.toString());
        body(customerBrowser.send("GET", "/admin/orders", null), 403);
        body(customerBrowser.send("GET", "/admin/drivers", null), 403);
    }

    @Test
    void returnedOrderVersionSupportsAssignmentAndStaleVersionsRemainRejected() throws Exception {
        UUID availableDriver = account("DRIVER");
        jdbc.update("INSERT INTO driver_profiles(user_id,state,created_at,updated_at) VALUES (?,'AVAILABLE',now(),now())", availableDriver);
        UUID eligibleOrder = createReadyOrder();

        JsonNode page = body(adminBrowser.send("GET", "/admin/orders?customerId=" + customer, null), 200);
        JsonNode summary = findOrder(page.get("items"), eligibleOrder);
        long returnedVersion = summary.get("version").asLong();
        JsonNode detail = body(adminBrowser.send("GET", "/admin/orders/" + eligibleOrder, null), 200);
        assertThat(detail.at("/order/version").asLong()).isEqualTo(returnedVersion);

        JsonNode assigned = body(adminBrowser.send("POST", "/admin/delivery-assignments",
                Map.of("orderId", eligibleOrder, "driverId", availableDriver, "orderVersion", returnedVersion)), 200);
        assertThat(assigned.get("orderId").asText()).isEqualTo(eligibleOrder.toString());
        assertThat(assigned.get("driverId").asText()).isEqualTo(availableDriver.toString());

        UUID staleOrder = createReadyOrder();
        JsonNode staleDetail = body(adminBrowser.send("GET", "/admin/orders/" + staleOrder, null), 200);
        long staleVersion = staleDetail.at("/order/version").asLong();
        jdbc.update("UPDATE orders SET version=version+1 WHERE id=?", staleOrder);
        JsonNode conflict = body(adminBrowser.send("POST", "/admin/delivery-assignments",
                Map.of("orderId", staleOrder, "driverId", driver, "orderVersion", staleVersion)), 409);
        assertThat(conflict.get("message").asText()).isEqualTo("Order changed; reload and retry");

        body(customerBrowser.send("GET", "/admin/orders/" + eligibleOrder, null), 403);
        assertThat(detail.toString()).doesNotContain("providerPaymentReference", "password", "authVersion", "session");
    }

    @Test
    void platformCancellationIsAuditedNotifiedAndReplayableForEachEligibleState() throws Exception {
        for (String initial : List.of("ACCEPTED", "PREPARING", "READY_FOR_PICKUP")) {
            UUID cancellable = createCancellableOrder(initial, true);
            UUID promotion = addRedemption(cancellable, true, false);
            var command = Map.of("orderVersion", 0, "reason", "Restaurant reported a kitchen outage");
            var path = cancellationPath(cancellable);
            body(customerBrowser.send("POST", path, command), 403);
            body(login(owner).send("POST", path, command), 403);

            JsonNode result = body(adminBrowser.send("POST", path, command), 200);
            assertThat(result.at("/orderStatus").asText()).isEqualTo("CANCELLED");
            assertThat(result.at("/orderVersion").asLong()).isEqualTo(1);
            assertThat(result.at("/paymentStatus").asText()).isEqualTo("VOIDED");
            var payment = body(adminBrowser.send("GET", "/admin/orders/" + cancellable, null), 200)
                    .at("/order/payment");
            assertThat(payment.at("/status").asText()).isEqualTo("VOIDED");
            assertThat(payment.at("/amount").decimalValue()).isPositive();
            assertThat(payment.at("/cashCollectibleAmount").decimalValue()).isZero();
            assertThat(body(adminBrowser.send("POST", path, command), 200)).isEqualTo(result);
            body(adminBrowser.send("POST", path, Map.of("orderVersion", 0, "reason", "Other reason")), 409);

            var entry = body(adminBrowser.send("GET", "/admin/audit-log?action=ORDER_CANCELLED&targetType=ORDER&targetId="
                    + cancellable, null), 200);
            assertThat(entry.at("/total").asInt()).isEqualTo(1);
            assertThat(entry.at("/items/0/actorId").asText()).isEqualTo(admin.toString());
            assertThat(entry.at("/items/0/reason").asText()).isEqualTo(command.get("reason"));
            assertThat(entry.at("/items/0/beforeState").asText()).isEqualTo(initial);
            assertThat(entry.at("/items/0/afterState").asText()).isEqualTo("CANCELLED");
            assertThat(entry.at("/items/0/occurredAt").asText()).isNotBlank();
            assertThat(jdbc.queryForList("""
                    SELECT recipient_user_id FROM notifications WHERE related_entity_id=? AND type='ORDER_CANCELLED'
                    """, UUID.class, cancellable)).containsExactlyInAnyOrder(customer, owner);
            assertThat(jdbc.queryForObject(
                    "SELECT count(*) FROM order_status_history WHERE order_id=? AND new_status='CANCELLED'",
                    Integer.class, cancellable)).isEqualTo(1);
            assertThat(jdbc.queryForObject(
                    "SELECT count(*) FROM payment_status_history h JOIN payments p ON p.id=h.payment_id WHERE p.order_id=? AND h.new_status='VOIDED'",
                    Integer.class, cancellable)).isEqualTo(1);
            assertThat(jdbc.queryForObject(
                    "SELECT count(*) FROM promotion_redemptions WHERE order_id=?", Integer.class, cancellable)).isEqualTo(1);
            assertThat(jdbc.queryForObject(
                    "SELECT discount_total FROM order_promotion_snapshots WHERE order_id=?", java.math.BigDecimal.class, cancellable))
                    .isEqualByComparingTo("10");
            assertThat(promotions.totalUses(promotion)).isZero();
            assertThat(promotions.customerUses(promotion, customer)).isZero();
        }
    }

    @Test
    void cancellationPreservesAssignedOrdersAndCollectedPaymentsAndRejectsStaleCommands() throws Exception {
        var command = Map.of("orderVersion", 0, "reason", "Restaurant cannot fulfill");
        body(adminBrowser.send("POST", cancellationPath(order), command), 409);
        assertThat(jdbc.queryForObject("SELECT status FROM delivery_assignments WHERE id=?", String.class, assignment))
                .isEqualTo("ACTIVE");

        UUID paid = createCancellableOrder("READY_FOR_PICKUP", false);
        jdbc.update("UPDATE payments SET status='PAID',version=version+1 WHERE order_id=?", paid);
        body(adminBrowser.send("POST", cancellationPath(paid), command), 409);
        assertThat(jdbc.queryForObject("SELECT status FROM payments WHERE order_id=?", String.class, paid)).isEqualTo("PAID");

        UUID stale = createCancellableOrder("ACCEPTED", false);
        body(adminBrowser.send("POST", cancellationPath(stale), Map.of("orderVersion", 1, "reason", "stale")), 409);
        body(adminBrowser.send("POST", cancellationPath(stale), Map.of("orderVersion", 0, "reason", " ")), 400);
        body(adminBrowser.send("POST", cancellationPath(createCancellableOrder("PLACED", false)), command), 409);
        assertThat(jdbc.queryForObject("SELECT status FROM orders WHERE id=?", String.class, stale)).isEqualTo("ACCEPTED");
    }

    @Test
    void expiredAndDisabledPromotionsRemainUnchanged() throws Exception {
        for (boolean expired : List.of(false, true)) {
            UUID cancellable = createCancellableOrder("ACCEPTED", true);
            UUID promotion = addRedemption(cancellable, expired, expired);
            body(adminBrowser.send("POST", cancellationPath(cancellable),
                    Map.of("orderVersion", 0, "reason", "Restaurant cannot fulfill")), 200);
            assertThat(promotions.totalUses(promotion)).isEqualTo(1);
            assertThat(jdbc.queryForObject("SELECT active FROM promotions WHERE id=?", Boolean.class, promotion))
                    .isEqualTo(expired);
        }
    }

    @Test
    void cancellationRollsBackAuditAndNotificationsWhenPromotionRestorationFails() throws Exception {
        UUID cancellable = createCancellableOrder("PREPARING", true);
        UUID promotion = addRedemption(cancellable, true, false);
        PromotionEvaluator target = AopTestUtils.getUltimateTargetObject(promotionEvaluator);
        doThrow(new IllegalStateException("Synthetic failure after cancellation writes"))
                .when(target).restoreForPlatformCancellation(eq(cancellable), any());

        body(adminBrowser.send("POST", cancellationPath(cancellable),
                Map.of("orderVersion", 0, "reason", "Kitchen outage")), 500);
        assertThat(jdbc.queryForObject("SELECT status FROM orders WHERE id=?", String.class, cancellable))
                .isEqualTo("PREPARING");
        assertThat(jdbc.queryForObject("SELECT status FROM payments WHERE order_id=?", String.class, cancellable))
                .isEqualTo("PENDING");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM admin_audit_log WHERE target_entity_id=?",
                Integer.class, cancellable)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM notifications WHERE related_entity_id=?",
                Integer.class, cancellable)).isZero();
        assertThat(promotions.totalUses(promotion)).isEqualTo(1);
    }

    @Test
    void simultaneousCancellationAndDriverAssignmentCannotBothCommit() throws Exception {
        UUID cancellable = createCancellableOrder("READY_FOR_PICKUP", false);
        UUID availableDriver = account("DRIVER");
        jdbc.update("INSERT INTO driver_profiles(user_id,state,created_at,updated_at) VALUES (?,'AVAILABLE',now(),now())",
                availableDriver);
        Browser dispatcher = login(admin);
        assertCancellationRace(cancellable, dispatcher, "/admin/delivery-assignments",
                Map.of("orderId", cancellable, "driverId", availableDriver, "orderVersion", 0));
        var cancel = "CANCELLED".equals(jdbc.queryForObject("SELECT status FROM orders WHERE id=?", String.class, cancellable));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM delivery_assignments WHERE order_id=? AND status='ACTIVE'",
                Integer.class, cancellable)).isEqualTo(cancel ? 0 : 1);
    }

    @Test
    void simultaneousCancellationAndRestaurantTransitionCannotBothCommit() throws Exception {
        UUID cancellable = createCancellableOrder("ACCEPTED", false);
        assertCancellationRace(cancellable, login(owner),
                "/restaurant-orders/" + cancellable + "/start-preparation", Map.of("version", 0));
        assertThat(jdbc.queryForObject("SELECT status FROM orders WHERE id=?", String.class, cancellable))
                .isIn("PREPARING", "CANCELLED");
    }

    void assertCancellationRace(UUID orderId, Browser concurrent, String path, Map<String, ?> command) throws Exception {
        var gate = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var cancel = pool.submit(() -> {
                assertThat(gate.await(5, TimeUnit.SECONDS)).isTrue();
                return adminBrowser.send("POST", cancellationPath(orderId),
                        Map.of("orderVersion", 0, "reason", "Kitchen outage"));
            });
            var other = pool.submit(() -> {
                assertThat(gate.await(5, TimeUnit.SECONDS)).isTrue();
                return concurrent.send("POST", path, command);
            });
            gate.countDown();
            assertThat(List.of(cancel.get(20, TimeUnit.SECONDS).statusCode(),
                    other.get(20, TimeUnit.SECONDS).statusCode())).containsExactlyInAnyOrder(200, 409);
        } finally {
            gate.countDown();
            pool.shutdownNow();
        }
    }

    String cancellationPath(UUID id) {
        return "/admin/orders/" + id + "/cancel";
    }

    UUID createCancellableOrder(String state, boolean discounted) {
        UUID id = UUID.randomUUID();
        int discount = discounted ? 10 : 0;
        jdbc.update("""
                INSERT INTO orders(id,customer_id,restaurant_id,branch_id,status,currency,merchandise_subtotal,
                 delivery_fee,discount_total,final_total,created_at,updated_at) VALUES (?,?,?,?,?,'EGP',100,10,?,?,now(),now())
                """, id, customer, restaurant, branch, state, discount, 110 - discount);
        jdbc.update("""
                INSERT INTO order_address_snapshots(order_id,street,building,city,country_code,created_at)
                 VALUES (?,'Customer Street','10','Cairo','EG',now())
                """, id);
        jdbc.update("""
                INSERT INTO payments(id,order_id,method,status,amount,currency,created_at,updated_at)
                 VALUES (?,?,'CASH','PENDING',?,'EGP',now(),now())
                """, UUID.randomUUID(), id, 110 - discount);
        return id;
    }

    UUID addRedemption(UUID id, boolean active, boolean expired) {
        UUID promotion = UUID.randomUUID();
        String code = "TEST-" + promotion.toString().substring(0, 8).toUpperCase(Locale.ROOT);
        jdbc.update("""
                INSERT INTO promotions(id,restaurant_id,code,name,discount_type,fixed_amount,active,ends_at,
                 total_usage_limit,per_customer_usage_limit,created_at,updated_at)
                 VALUES (?,?,?,'Test offer','FIXED_AMOUNT',10,?,
                  CASE WHEN ? THEN now() - interval '1 day' ELSE NULL END,1,1,now(),now())
                """, promotion, restaurant, code, active, expired);
        jdbc.update("""
                INSERT INTO order_promotion_snapshots(order_id,promotion_id,restaurant_id,code,name,discount_type,discount_total,created_at)
                 VALUES (?,?,?,?,'Test offer','FIXED_AMOUNT',10,now())
                """, id, promotion, restaurant, code);
        jdbc.update("INSERT INTO promotion_redemptions(id,promotion_id,customer_id,order_id,redeemed_at) VALUES (?,?,?,?,now())",
                UUID.randomUUID(), promotion, customer, id);
        return promotion;
    }

    UUID createReadyOrder() {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO orders(id,customer_id,restaurant_id,branch_id,status,currency,merchandise_subtotal,delivery_fee,discount_total,final_total,created_at,updated_at)" +
                " VALUES (?,?,?,?,'READY_FOR_PICKUP','EGP',100,10,0,110,now(),now())", id, customer, restaurant, branch);
        return id;
    }

    JsonNode findOrder(JsonNode items, UUID id) {
        for (JsonNode item : items) if (id.toString().equals(item.get("id").asText())) return item;
        throw new AssertionError("Expected Admin Order summary for " + id);
    }

    @Test
    void writesRequireCsrfReasonsAreBoundedAndAuditRowsAreImmutable() throws Exception {
        String token = adminBrowser.csrf; adminBrowser.csrf = null;
        body(adminBrowser.send("POST", "/admin/users/" + target + "/suspension", Map.of("reason", "no csrf")), 403);
        adminBrowser.csrf = token;
        body(adminBrowser.send("POST", "/admin/users/" + target + "/suspension", Map.of("reason", "x".repeat(1001))), 400);
        body(adminBrowser.send("POST", "/admin/users/" + target + "/suspension", Map.of("reason", "valid", "actorId", target)), 400);
        body(adminBrowser.send("POST", "/admin/users/" + target + "/suspension", Map.of("reason", "valid")), 200);
        UUID auditId = jdbc.queryForObject("SELECT id FROM admin_audit_log WHERE target_entity_id=?", UUID.class, target);
        assertThatThrownBy(() -> jdbc.update("UPDATE admin_audit_log SET reason='tampered' WHERE id=?", auditId))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("DELETE FROM admin_audit_log WHERE id=?", auditId))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
