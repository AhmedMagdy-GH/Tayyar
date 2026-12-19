package com.tayyar.delivery.zone;

import com.tayyar.auth.SessionPrincipal;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
@PreAuthorize("hasRole('CUSTOMER')")
public class ServiceabilityService {
    private final ServiceabilityQuery query;

    public ServiceabilityService(ServiceabilityQuery query) {
        this.query = query;
    }

    public DeliveryDtos.Eligibility forAddress(SessionPrincipal actor, UUID branch, UUID address) {
        return query.forOwnedAddress(actor.id(), branch, address);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<DeliveryDtos.CheckoutQuote> lockQuote(UUID zone, UUID branch) {
        return query.lockQuote(zone, branch);
    }
}
