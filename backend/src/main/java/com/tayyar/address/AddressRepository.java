package com.tayyar.address;

import jakarta.persistence.LockModeType;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.*;

public interface AddressRepository extends JpaRepository<CustomerAddress, UUID> {
    Optional<CustomerAddress> findByIdAndUserId(UUID id, UUID userId);

    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select address from CustomerAddress address where address.id=:id and address.userId=:userId")
    Optional<CustomerAddress> lockOwnedForCheckout(@Param("id") UUID id, @Param("userId") UUID userId);

    org.springframework.data.domain.Page<CustomerAddress> findByUserId(
            UUID userId, Pageable pageable);

    long countByUserId(UUID userId);
}
