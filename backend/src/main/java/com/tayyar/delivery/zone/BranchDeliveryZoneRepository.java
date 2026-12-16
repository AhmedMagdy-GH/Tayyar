package com.tayyar.delivery.zone;

import jakarta.persistence.LockModeType;

import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;

import java.util.*;

public interface BranchDeliveryZoneRepository extends JpaRepository<BranchDeliveryZone, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from BranchDeliveryZone r where r.branchId=:branch and r.deliveryZoneId=:zone")
    Optional<BranchDeliveryZone> lock(UUID branch, UUID zone);

    String RULE_LOCATION = """
            select r as branchRule, z.name as zoneName, c.name as cityName
            from BranchDeliveryZone r
            join DeliveryZone z on z.id = r.deliveryZoneId
            join City c on c.id = z.cityId
            where r.branchId = :branch
            """;

    @Query(RULE_LOCATION + " and r.deliveryZoneId = :zone")
    Optional<LocatedRule> findLocated(UUID branch, UUID zone);

    @Query(value = RULE_LOCATION, countQuery = "select count(r) from BranchDeliveryZone r where r.branchId = :branch")
    Page<LocatedRule> findLocated(UUID branch, Pageable page);

    interface LocatedRule {
        BranchDeliveryZone getBranchRule();
        String getZoneName();
        String getCityName();

        default DeliveryDtos.RuleView view() {
            return getBranchRule().view(getZoneName(), getCityName());
        }
    }
}
