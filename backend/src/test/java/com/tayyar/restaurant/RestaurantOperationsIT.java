package com.tayyar.restaurant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.tayyar.email.TransactionalEmailDelivery;

import com.tayyar.support.PostgresIntegrationTest;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"tayyar.identity.login-limit=1000", "tayyar.identity.csrf-limit=1000"})
class RestaurantOperationsIT extends PostgresIntegrationTest {
    private static final String PASSWORD = "Restaurant operations password!";

    @Value("${local.server.port}")
    int port;

    @Autowired ObjectMapper json;
    @MockitoSpyBean JdbcTemplate jdbc;
    @Autowired PasswordEncoder passwords;
    @Autowired PlatformTransactionManager transactions;
    @MockitoBean TransactionalEmailDelivery emailDelivery;

    private final Map<String, String> links = new ConcurrentHashMap<>();

    @BeforeEach
    void captureInvitationMail() {
        when(emailDelivery.send(any(UUID.class), anyString(), anyString(), anyString())).thenAnswer(invocation -> {
            String message = invocation.getArgument(3);
            links.put(invocation.getArgument(1), message.substring(message.indexOf("#token=") + 7));
            return TransactionalEmailDelivery.Outcome.SIMULATED;
        });
    }

    private final HttpClient http = HttpClient.newHttpClient();

    @Test
    void staffPageKeepsCountMembersAndGrantsInOneReadSnapshot() throws Exception {
        var owner = account("RESTAURANT_OWNER");
        var staff = account("CUSTOMER");
        UUID restaurant = restaurant(owner.id(), "Snapshot kitchen");
        UUID assignedBranch = branch(restaurant, "Assigned branch");
        var reader = login(owner);
        var writer = login(owner);
        addStaff(reader, restaurant, staff);
        body(writer.send("PUT", branchStaffPath(restaurant, assignedBranch, staff.id()), Map.of("version", 0)), 200);

        var counted = new CountDownLatch(1);
        var writerCommitted = new CountDownLatch(1);
        doAnswer(invocation -> {
            var total = invocation.callRealMethod();
            counted.countDown();
            if (!writerCommitted.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Writer did not commit");
            return total;
        }).when(jdbc).queryForObject(eq("SELECT count(*) FROM restaurant_memberships WHERE restaurant_id=? AND membership_type='STAFF'"),
                eq(Long.class), eq(restaurant));

        var pool = Executors.newSingleThreadExecutor();
        try {
            var page = pool.submit(() -> body(reader.send("GET", staffPath(restaurant) + "?size=20", null), 200));
            assertThat(counted.await(10, TimeUnit.SECONDS)).isTrue();
            body(writer.send("DELETE", staffPath(restaurant) + "/" + staff.id(), null), 204);
            writerCommitted.countDown();
            var snapshot = page.get(10, TimeUnit.SECONDS);
            assertThat(snapshot.get("total").asInt()).isEqualTo(1);
            assertThat(snapshot.get("items").size()).isEqualTo(1);
            var member = snapshot.get("items").get(0);
            assertThat(member.get("userId").asText()).isEqualTo(staff.id().toString());
            assertThat(member.get("branches").get(0).get("branchId").asText()).isEqualTo(assignedBranch.toString());

            var fresh = body(reader.send("GET", staffPath(restaurant) + "?size=20", null), 200);
            assertThat(fresh.get("total").asInt()).isZero();
            assertThat(fresh.get("items").size()).isZero();
        } finally {
            writerCommitted.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    void contextRequiresAnOperationalRoleAndOwnersSeeOnlyOwnedRestaurants() throws Exception {
        var owner = account("RESTAURANT_OWNER");
        var foreignOwner = account("RESTAURANT_OWNER");
        var customer = account("CUSTOMER");
        var admin = account("ADMIN");
        UUID owned = restaurant(owner.id(), "Owned Kitchen");
        UUID visibleBranch = branch(owned, "Owned Branch");
        UUID foreign = restaurant(foreignOwner.id(), "Foreign Kitchen");
        branch(foreign, "Foreign Branch");

        assertThat(new Browser().send("GET", "/restaurant-operations/context", null).statusCode())
                .isEqualTo(401);
        assertThat(
                        login(customer)
                                .send("GET", "/restaurant-operations/context", null)
                                .statusCode())
                .isEqualTo(403);
        assertThat(
                        login(admin)
                                .send("GET", "/restaurant-operations/context", null)
                                .statusCode())
                .isEqualTo(403);

        JsonNode contexts =
                body(
                        login(owner)
                                .send("GET", "/restaurant-operations/context", null),
                        200);
        assertThat(contexts.size()).isEqualTo(1);
        assertThat(contexts.get(0).get("restaurantId").asText()).isEqualTo(owned.toString());
        assertThat(contexts.get(0).get("role").asText()).isEqualTo("OWNER");
        assertThat(contexts.get(0).get("branches").get(0).get("branchId").asText())
                .isEqualTo(visibleBranch.toString());
        assertThat(contexts.toString()).doesNotContain(foreign.toString());
    }

    @Test
    void ownerInvitesByNormalizedEmailWithoutGrantingAccessOrRevealingAccountExistence() throws Exception {
        var owner = account("RESTAURANT_OWNER");
        var foreignOwner = account("RESTAURANT_OWNER");
        var target = account("CUSTOMER");
        var suspended = account("CUSTOMER");
        jdbc.update("UPDATE users SET status='SUSPENDED' WHERE id=?", suspended.id());
        UUID restaurant = restaurant(owner.id(), "Staff Kitchen");
        UUID foreignRestaurant = restaurant(foreignOwner.id(), "Other Kitchen");
        Browser ownerBrowser = login(owner);
        Browser targetBrowser = login(target);
        Browser foreignBrowser = login(foreignOwner);

        body(foreignBrowser.send("GET", staffPath(restaurant), null), 404);
        body(foreignBrowser.send("GET", staffPath(restaurant) + "/invitations", null), 404);
        var invitation = invite(ownerBrowser, restaurant, "  " + target.email().toUpperCase() + "  ");
        assertThat(invitation.get("email").asText()).isEqualTo(target.email());
        assertThat(invitation.get("state").asText()).isEqualTo("PENDING");
        assertThat(invitation.get("deliveryState").asText()).isEqualTo("SIMULATED");
        assertThat(invitation.toString()).doesNotContain(links.get(target.email()), "userId", "token");
        assertThat(body(ownerBrowser.send("GET", staffPath(restaurant), null), 200).get("total").asLong()).isZero();
        assertThat(roleCount(target.id(), "RESTAURANT_STAFF")).isZero();
        body(targetBrowser.send("GET", "/restaurant-operations/context", null), 403);
        body(targetBrowser.send("GET", "/staff-invitations/acceptance", null), 403);

        assertThat(invite(ownerBrowser, restaurant, target.email()).get("id")).isEqualTo(invitation.get("id"));
        for (String address : List.of("missing-" + UUID.randomUUID() + "@example.com", suspended.email(), owner.email())) {
            assertThat(invite(ownerBrowser, restaurant, address).get("state").asText()).isEqualTo("PENDING");
        }
        body(ownerBrowser.send("POST", staffPath(restaurant) + "/invitations",
                Map.of("email", target.email(), "role", "OWNER", "branchIds", List.of())), 400);
        body(ownerBrowser.send("POST", staffPath(restaurant), Map.of("email", "bad", "membershipType", "OWNER")), 400);
        body(foreignBrowser.send("POST", "/staff-invitations/acceptance", Map.of("token", links.get(target.email()))), 404);
        body(new Browser().send("POST", "/staff-invitations/acceptance", Map.of("token", links.get(target.email()))), 403);

        accept(targetBrowser, target.email());
        assertThat(targetBrowser.send("GET", "/users/me", null).statusCode()).isEqualTo(401);
        var listed = body(ownerBrowser.send("GET", staffPath(restaurant), null), 200);
        assertThat(listed.get("total").asLong()).isEqualTo(1);
        var staff = listed.get("items").get(0);
        assertThat(fieldNames(staff)).containsExactlyInAnyOrder(
                "userId", "fullName", "email", "createdAt", "accessVerified", "branches");
        assertThat(staff.get("userId").asText()).isEqualTo(target.id().toString());
        assertThat(staff.get("accessVerified").asBoolean()).isTrue();
        var current = login(target);
        assertThat(body(current.send("GET", "/users/me", null), 200).get("emailVerified").asBoolean()).isTrue();
        body(current.send("GET", staffPath(restaurant), null), 403);
        accept(current, target.email());
        assertThat(eventCount(invitation.get("id").asText(), "ACCEPTED")).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT token_hash FROM staff_invitations WHERE id=?",
                String.class, UUID.fromString(invitation.get("id").asText()))).matches("[a-f0-9]{64}");

        body(foreignBrowser.send("DELETE", staffPath(restaurant) + "/" + target.id(), null), 404);
        body(ownerBrowser.send("DELETE", staffPath(foreignRestaurant) + "/" + target.id(), null), 404);
        body(ownerBrowser.send("DELETE", staffPath(restaurant) + "/" + target.id(), null), 204);
        assertThat(body(ownerBrowser.send("GET", staffPath(restaurant), null), 200).get("total").asLong()).isZero();
    }

    @Test
    void staffDiscoversOnlyAssignedBranchesAcrossMultipleRestaurantsAndCanUseQueue()
            throws Exception {
        var firstOwner = account("RESTAURANT_OWNER");
        var secondOwner = account("RESTAURANT_OWNER");
        var foreignOwner = account("RESTAURANT_OWNER");
        var staff = account("CUSTOMER");
        UUID first = restaurant(firstOwner.id(), "First Kitchen");
        UUID second = restaurant(secondOwner.id(), "Second Kitchen");
        UUID foreign = restaurant(foreignOwner.id(), "Foreign Kitchen");
        UUID firstAssigned = branch(first, "First Assigned");
        UUID firstUnassigned = branch(first, "First Hidden");
        UUID secondAssigned = branch(second, "Second Assigned");
        UUID foreignBranch = branch(foreign, "Foreign Hidden");

        Browser firstBrowser = login(firstOwner);
        Browser secondBrowser = login(secondOwner);
        addStaff(firstBrowser, first, staff);
        addStaff(secondBrowser, second, staff);
        body(
                firstBrowser.send(
                        "PUT",
                        branchStaffPath(first, firstAssigned, staff.id()),
                        Map.of("version", 0)),
                200);
        body(
                secondBrowser.send(
                        "PUT",
                        branchStaffPath(second, secondAssigned, staff.id()),
                        Map.of("version", 0)),
                200);

        JsonNode firstStaff = body(firstBrowser.send("GET", staffPath(first), null), 200);
        assertThat(firstStaff.toString())
                .contains(firstAssigned.toString())
                .doesNotContain(secondAssigned.toString());

        Browser staffBrowser = login(staff);
        JsonNode contexts =
                body(staffBrowser.send("GET", "/restaurant-operations/context", null), 200);
        assertThat(contexts.size()).isEqualTo(2);
        assertThat(contexts.toString())
                .contains(first.toString(), second.toString(), firstAssigned.toString(), secondAssigned.toString())
                .doesNotContain(firstUnassigned.toString(), foreign.toString(), foreignBranch.toString());
        assertThat(contexts.get(0).get("role").asText()).isEqualTo("STAFF");

        body(
                staffBrowser.send(
                        "GET",
                        "/restaurant-orders?restaurantId="
                                + first
                                + "&branchId="
                                + firstAssigned,
                        null),
                200);
        assertThat(
                        staffBrowser
                                .send(
                                        "GET",
                                        "/restaurant-orders?restaurantId="
                                                + first
                                                + "&branchId="
                                                + firstUnassigned,
                                        null)
                                .statusCode())
                .isEqualTo(404);
        assertThat(
                        staffBrowser
                                .send(
                                        "GET",
                                        "/restaurant-orders?restaurantId="
                                                + foreign
                                                + "&branchId="
                                                + foreignBranch,
                                        null)
                                .statusCode())
                .isEqualTo(404);
    }

    @Test
    void roleLifecycleInvalidatesSessionsOnlyWhenGlobalCapabilityChanges() throws Exception {
        var firstOwner = account("RESTAURANT_OWNER");
        var secondOwner = account("RESTAURANT_OWNER");
        var staff = account("CUSTOMER");
        UUID first = restaurant(firstOwner.id(), "First Role Kitchen");
        UUID second = restaurant(secondOwner.id(), "Second Role Kitchen");
        Browser staleCustomerSession = login(staff);
        Browser firstBrowser = login(firstOwner);
        Browser secondBrowser = login(secondOwner);

        addStaff(firstBrowser, first, staff);
        assertThat(staleCustomerSession.send("GET", "/users/me", null).statusCode()).isEqualTo(401);
        addStaff(secondBrowser, second, staff);
        assertThat(roleCount(staff.id(), "RESTAURANT_STAFF")).isEqualTo(1);

        Browser staffBrowser = login(staff);
        body(
                firstBrowser.send("DELETE", staffPath(first) + "/" + staff.id(), null),
                204);
        assertThat(roleCount(staff.id(), "RESTAURANT_STAFF")).isEqualTo(1);
        JsonNode remaining =
                body(staffBrowser.send("GET", "/restaurant-operations/context", null), 200);
        assertThat(remaining.size()).isEqualTo(1);
        assertThat(remaining.get(0).get("restaurantId").asText()).isEqualTo(second.toString());

        body(
                secondBrowser.send("DELETE", staffPath(second) + "/" + staff.id(), null),
                204);
        assertThat(roleCount(staff.id(), "RESTAURANT_STAFF")).isZero();
        assertThat(
                        staffBrowser
                                .send("GET", "/restaurant-operations/context", null)
                                .statusCode())
                .isEqualTo(401);
        assertThat(
                        login(staff)
                                .send("GET", "/restaurant-operations/context", null)
                                .statusCode())
                .isEqualTo(403);
    }

    @Test
    void concurrentInvitationsAndAcceptanceHaveOneEffect() throws Exception {
        var owner = account("RESTAURANT_OWNER");
        var target = account("CUSTOMER");
        UUID restaurant = restaurant(owner.id(), "Concurrent Kitchen");
        Browser first = login(owner);
        Browser second = login(owner);
        var start = new CountDownLatch(1);

        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var one =
                    executor.submit(
                            () -> {
                                start.await();
                                return first.send(
                                                "POST",
                                                staffPath(restaurant),
                                                Map.of("email", target.email()))
                                        .statusCode();
                            });
            var two =
                    executor.submit(
                            () -> {
                                start.await();
                                return second.send(
                                                "POST",
                                                staffPath(restaurant),
                                                Map.of("email", target.email()))
                                        .statusCode();
                            });
            start.countDown();
            var statuses = List.of(one.get(15, TimeUnit.SECONDS), two.get(15, TimeUnit.SECONDS));
            assertThat(statuses).contains(202).allMatch(status -> status == 202 || status == 409);
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM staff_invitations WHERE restaurant_id=?",
                Integer.class, restaurant)).isEqualTo(1);
        assertThat(roleCount(target.id(), "RESTAURANT_STAFF")).isZero();
        verify(emailDelivery).send(any(UUID.class), eq(target.email()), anyString(), anyString());
        var targetFirst = login(target);
        var targetSecond = login(target);
        var release = new CountDownLatch(1);
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var firstResult = executor.submit(() -> {
                if (!release.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("Acceptance did not start");
                return targetFirst.send("POST", "/staff-invitations/acceptance", Map.of("token", links.get(target.email())))
                        .statusCode();
            });
            var secondResult = executor.submit(() -> {
                if (!release.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("Acceptance did not start");
                return targetSecond.send("POST", "/staff-invitations/acceptance", Map.of("token", links.get(target.email())))
                        .statusCode();
            });
            release.countDown();
            var statuses = List.of(firstResult.get(15, TimeUnit.SECONDS), secondResult.get(15, TimeUnit.SECONDS));
            assertThat(statuses).contains(200).allMatch(status -> status == 200 || status == 401);
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM staff_invitation_audit WHERE restaurant_id=? AND event='ACCEPTED'",
                Integer.class, restaurant)).isEqualTo(1);
        assertThat(
                        jdbc.queryForObject(
                                "SELECT count(*) FROM restaurant_memberships WHERE restaurant_id=?"
                                        + " AND user_id=? AND membership_type='STAFF'",
                                Integer.class,
                                restaurant,
                                target.id()))
                .isEqualTo(1);
        assertThat(roleCount(target.id(), "RESTAURANT_STAFF")).isEqualTo(1);
    }

    @Test
    void membershipRemovalAndBranchAssignmentRemainAtomic() throws Exception {
        var owner = account("RESTAURANT_OWNER");
        var target = account("CUSTOMER");
        UUID restaurant = restaurant(owner.id(), "Removal Kitchen");
        UUID branch = branch(restaurant, "Removal Branch");
        Browser creator = login(owner);
        Browser remover = login(owner);
        addStaff(creator, restaurant, target);
        var start = new CountDownLatch(1);

        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var assignment =
                    executor.submit(
                            () -> {
                                start.await();
                                return creator.send(
                                                "PUT",
                                                branchStaffPath(restaurant, branch, target.id()),
                                                Map.of("version", 0))
                                        .statusCode();
                            });
            var removal =
                    executor.submit(
                            () -> {
                                start.await();
                                return remover.send(
                                                "DELETE",
                                                staffPath(restaurant) + "/" + target.id(),
                                                null)
                                        .statusCode();
                            });
            start.countDown();
            assertThat(removal.get(15, TimeUnit.SECONDS)).isEqualTo(204);
            assertThat(assignment.get(15, TimeUnit.SECONDS)).isIn(200, 400);
        }
        assertThat(
                        jdbc.queryForObject(
                                "SELECT count(*) FROM restaurant_memberships WHERE restaurant_id=?"
                                        + " AND user_id=?",
                                Integer.class,
                                restaurant,
                                target.id()))
                .isZero();
        assertThat(
                        jdbc.queryForObject(
                                "SELECT count(*) FROM branch_staff_assignments WHERE restaurant_id=?"
                                        + " AND user_id=?",
                                Integer.class,
                                restaurant,
                                target.id()))
                .isZero();
    }

    @Test
    void rotatesFailedDeliveryTokensAndChecksRevocationExpirationAndTenantScope() throws Exception {
        var owner = account("RESTAURANT_OWNER");
        var anotherOwner = account("RESTAURANT_OWNER");
        var target = account("CUSTOMER");
        var restaurant = restaurant(owner.id(), "Invitation scope");
        var foreign = restaurant(anotherOwner.id(), "Foreign invitation scope");
        var allowedBranch = branch(restaurant, "Approved work");
        var foreignBranch = branch(foreign, "Foreign work");
        var ownerBrowser = login(owner);
        var targetBrowser = login(target);
        String invitations = staffPath(restaurant) + "/invitations";
        body(ownerBrowser.send("POST", invitations, Map.of(
                "email", target.email(), "role", "STAFF", "branchIds", List.of(foreignBranch))), 400);
        var deliveryFailed = new java.util.concurrent.atomic.AtomicBoolean(true);
        when(emailDelivery.send(any(UUID.class), eq(target.email()), anyString(), anyString())).thenAnswer(invocation -> {
            String message = invocation.getArgument(3);
            links.put(target.email(), message.substring(message.indexOf("#token=") + 7));
            return deliveryFailed.getAndSet(false)
                    ? TransactionalEmailDelivery.Outcome.FAILED : TransactionalEmailDelivery.Outcome.SIMULATED;
        });
        var offer = Map.of("email", target.email(), "role", "STAFF", "branchIds", List.of(allowedBranch));
        var first = body(ownerBrowser.send("POST", invitations, offer), 202);
        String id = first.get("id").asText();
        String oldToken = links.get(target.email());
        assertThat(first.get("deliveryState").asText()).isEqualTo("FAILED");
        assertThat(eventCount(id, "DELIVERY_FAILED")).isEqualTo(1);
        assertThat(roleCount(target.id(), "RESTAURANT_STAFF")).isZero();

        var resumed = body(ownerBrowser.send("POST", invitations + "/" + id + "/resend", null), 202);
        assertThat(resumed.get("deliveryState").asText()).isEqualTo("SIMULATED");
        assertThat(links.get(target.email())).isNotEqualTo(oldToken);
        body(targetBrowser.send("POST", "/staff-invitations/acceptance", Map.of("token", oldToken)), 404);
        var foreignBrowser = login(anotherOwner);
        body(foreignBrowser.send("POST", invitations + "/" + id + "/revoke", null), 404);
        body(ownerBrowser.send("POST", invitations + "/" + id + "/revoke", null), 200);
        body(targetBrowser.send("POST", "/staff-invitations/acceptance", Map.of("token", links.get(target.email()))), 404);

        var expired = body(ownerBrowser.send("POST", invitations, offer), 202);
        UUID expiredId = UUID.fromString(expired.get("id").asText());
        jdbc.update("UPDATE staff_invitations SET created_at=now()-interval '2 days',expires_at=now()-interval '1 day' WHERE id=?",
                expiredId);
        body(targetBrowser.send("POST", "/staff-invitations/acceptance", Map.of("token", links.get(target.email()))), 404);
        assertThat(eventCount(expiredId.toString(), "EXPIRED")).isEqualTo(1);

        var finalOffer = body(ownerBrowser.send("POST", invitations, offer), 202);
        accept(targetBrowser, target.email());
        assertThat(eventCount(finalOffer.get("id").asText(), "PERMISSION_ACTIVATED")).isEqualTo(1);
        var assigned = jdbc.queryForList("SELECT branch_id FROM branch_staff_assignments WHERE user_id=?", UUID.class, target.id());
        assertThat(assigned).containsExactly(allowedBranch);
    }

    @Test
    void reactivatesOnlyTheInvitedLegacyMembershipAndRequiresReverificationAfterEmailChange() throws Exception {
        var firstOwner = account("RESTAURANT_OWNER");
        var secondOwner = account("RESTAURANT_OWNER");
        var staff = account("CUSTOMER", "RESTAURANT_STAFF");
        UUID first = restaurant(firstOwner.id(), "First restricted restaurant");
        UUID second = restaurant(secondOwner.id(), "Second restricted restaurant");
        UUID originalBranch = branch(first, "Retained branch");
        UUID otherBranch = branch(second, "Unverified branch");
        for (var restaurant : List.of(first, second)) {
            jdbc.update("INSERT INTO restaurant_memberships(restaurant_id,user_id,membership_type,created_at) VALUES (?,?,'STAFF',now())",
                    restaurant, staff.id());
        }
        jdbc.update("INSERT INTO branch_staff_assignments VALUES (?,?,?,?,now()),(?,?,?,?,now())",
                originalBranch, first, staff.id(), firstOwner.id(), otherBranch, second, staff.id(), secondOwner.id());
        Browser onlyCustomer = login(staff);
        body(onlyCustomer.send("GET", "/restaurant-operations/context", null), 403);
        var user = body(onlyCustomer.send("GET", "/users/me", null), 200);
        assertThat(user.get("roles").toString()).contains("CUSTOMER").doesNotContain("RESTAURANT_STAFF");
        addStaff(login(firstOwner), first, staff);
        var verified = login(staff);
        var contexts = body(verified.send("GET", "/restaurant-operations/context", null), 200);
        assertThat(contexts.toString()).contains(first.toString(), originalBranch.toString())
                .doesNotContain(second.toString(), otherBranch.toString());
        body(verified.send("GET", "/restaurant-orders?restaurantId=" + second, null), 404);
        var formerOwner = login(secondOwner);
        invite(formerOwner, second, staff.email());
        body(formerOwner.send("DELETE", staffPath(second) + "/" + staff.id(), null), 204);
        body(verified.send("POST", "/staff-invitations/acceptance", Map.of("token", links.get(staff.email()))), 404);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM restaurant_memberships WHERE restaurant_id=? AND user_id=?",
                Integer.class, second, staff.id())).isZero();


        var changed = new Account(staff.id(), "changed-" + staff.id() + "@example.com");
        jdbc.update("UPDATE users SET email=? WHERE id=?", changed.email(), staff.id());
        body(verified.send("GET", "/restaurant-operations/context", null), 401);
        var after = login(changed);
        body(after.send("GET", "/restaurant-operations/context", null), 403);
        assertThat(body(after.send("GET", "/users/me", null), 200).get("emailVerified").asBoolean()).isFalse();
        addStaff(login(firstOwner), first, changed);
        var restored = body(login(changed).send("GET", "/restaurant-operations/context", null), 200);
        assertThat(restored.toString()).contains(originalBranch.toString()).doesNotContain(otherBranch.toString());
    }

    private Account account(String... roles) {
        UUID id = UUID.randomUUID();
        String email = id + "@example.com";
        jdbc.update(
                "INSERT INTO users(id,full_name,email,password_hash,status,created_at,updated_at)"
                        + " VALUES (?,'Restaurant User',?,?,'ACTIVE',now(),now())",
                id,
                email,
                passwords.encode(PASSWORD));
        for (String role : roles)
            jdbc.update("INSERT INTO user_roles(user_id,role_name) VALUES (?,?)", id, role);
        return new Account(id, email);
    }

    private UUID restaurant(UUID owner, String name) {
        UUID application = UUID.randomUUID();
        UUID restaurant = UUID.randomUUID();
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
                                    "INSERT INTO application_submissions VALUES"
                                            + " (?,1,?,'Restaurant operations',now())",
                                    application,
                                    name);
                            jdbc.update(
                                    "INSERT INTO"
                                            + " restaurants(id,application_id,name,description,status,created_at,updated_at)"
                                            + " VALUES (?,?,?,'Operations','ACTIVE',now(),now())",
                                    restaurant,
                                    application,
                                    name);
                            jdbc.update(
                                    "INSERT INTO restaurant_memberships VALUES"
                                            + " (?,?,'OWNER',now())",
                                    restaurant,
                                    owner);
                        });
        return restaurant;
    }

    private UUID branch(UUID restaurant, String name) {
        UUID branch = UUID.randomUUID();
        jdbc.update(
                "INSERT INTO"
                        + " branches(id,restaurant_id,name,address_line1,city,country_code,timezone,delivery_model,status,created_at,updated_at)"
                        + " VALUES"
                        + " (?,?,?,'Street','Cairo','EG','Africa/Cairo','RESTAURANT_DELIVERY','ACTIVE',now(),now())",
                branch,
                restaurant,
                name);
        return branch;
    }

    private JsonNode invite(Browser owner, UUID restaurant, String email) throws Exception {
        return body(owner.send("POST", staffPath(restaurant), Map.of("email", email)), 202);
    }

    private void accept(Browser target, String email) throws Exception {
        body(target.send("POST", "/staff-invitations/acceptance", Map.of("token", links.get(email))), 200);
    }

    private void addStaff(Browser owner, UUID restaurant, Account account) throws Exception {
        invite(owner, restaurant, account.email());
        accept(login(account), account.email());
    }

    private int eventCount(String id, String event) {
        return jdbc.queryForObject("SELECT count(*) FROM staff_invitation_audit WHERE invitation_id=? AND event=?",
                Integer.class, UUID.fromString(id), event);
    }

    private int roleCount(UUID user, String role) {
        return jdbc.queryForObject(
                "SELECT count(*) FROM user_roles WHERE user_id=? AND role_name=?",
                Integer.class,
                user,
                role);
    }

    private String staffPath(UUID restaurant) {
        return "/restaurants/" + restaurant + "/staff";
    }

    private String branchStaffPath(UUID restaurant, UUID branch, UUID user) {
        return "/restaurants/" + restaurant + "/branches/" + branch + "/staff/" + user;
    }

    private Set<String> fieldNames(JsonNode node) {
        var fields = new java.util.HashSet<String>();
        node.propertyStream().forEach(entry -> fields.add(entry.getKey()));
        return fields;
    }

    private Browser login(Account account) throws Exception {
        Browser browser = new Browser();
        browser.csrf();
        body(
                browser.send(
                        "POST",
                        "/auth/session",
                        Map.of("email", account.email(), "password", PASSWORD)),
                204);
        browser.csrf();
        return browser;
    }

    private JsonNode body(HttpResponse<String> response, int status) throws Exception {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
        return response.body().isBlank() ? null : json.readTree(response.body());
    }

    private record Account(UUID id, String email) {}

    private final class Browser {
        private String cookie;
        private String token;

        private HttpResponse<String> send(String method, String path, Object input)
                throws Exception {
            var request =
                    HttpRequest.newBuilder(
                            URI.create("http://localhost:" + port + "/api/v1" + path));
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
                if (value.startsWith("SESSION="))
                    cookie = value.substring(0, value.indexOf(';'));
            return response;
        }

        private void csrf() throws Exception {
            JsonNode response = body(send("GET", "/auth/csrf", null), 200);
            token = response.get("token").asText();
        }
    }
}
