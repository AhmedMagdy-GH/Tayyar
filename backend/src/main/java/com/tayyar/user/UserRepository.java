package com.tayyar.user;

import org.springframework.data.jpa.repository.*;

import java.util.*;

public interface UserRepository extends JpaRepository<User, UUID> {
    @EntityGraph(attributePaths = "roles")
    Optional<User> findByEmail(String email);

    @EntityGraph(attributePaths = "roles")
    Optional<User> findWithRolesById(UUID id);

    @Query("select u.status as status, u.authVersion as authVersion from User u where u.id = :id")
    Optional<SecurityState> findSecurityStateById(UUID id);

    @Query(value = """
            SELECT EXISTS(SELECT 1 FROM verified_restaurant_staff WHERE user_id=:id)
            """, nativeQuery = true)
    boolean hasVerifiedRestaurantStaffAccess(UUID id);

    interface SecurityState {
        AccountStatus getStatus();

        long getAuthVersion();
    }
}
