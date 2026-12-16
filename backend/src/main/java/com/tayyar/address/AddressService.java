package com.tayyar.address;

import static com.tayyar.address.AddressDtos.*;

import com.tayyar.auth.SessionPrincipal;
import com.tayyar.delivery.zone.ServiceabilityQuery;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.Optional;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
@PreAuthorize("hasRole('CUSTOMER')")
public class AddressService {
    private final AddressRepository addresses;
    private final AddressJournal journal;
    private final Clock clock;
    private final ServiceabilityQuery serviceability;

    public AddressService(
            AddressRepository addresses,
            AddressJournal journal,
            Clock clock,
            ServiceabilityQuery serviceability) {
        this.addresses = addresses;
        this.journal = journal;
        this.clock = clock;
        this.serviceability = serviceability;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<View> lockForCheckout(SessionPrincipal actor, UUID address) {
        return addresses.lockOwnedForCheckout(address, actor.id()).map(CustomerAddress::view);
    }

    public Page list(SessionPrincipal actor, Window window) {
        var rows =
                addresses.findByUserId(
                        actor.id(),
                        PageRequest.of(
                                window.page(),
                                window.size(),
                                Sort.by(Sort.Direction.DESC, "createdAt", "id")));
        return new Page(
                rows.map(CustomerAddress::view).getContent(),
                window.page(),
                window.size(),
                rows.getTotalElements());
    }

    public View details(SessionPrincipal actor, UUID id) {
        return owned(actor, id).view();
    }

    @Transactional
    public View create(SessionPrincipal actor, Profile input) {
        return createAddress(actor, input, null);
    }

    @Transactional
    public View createWithZone(SessionPrincipal actor, CreateWithZone input) {
        return createAddress(actor, input.profile(), input.zone().deliveryZoneId());
    }

    private View createAddress(SessionPrincipal actor, Profile profile, UUID zone) {
        journal.lockUser(actor.id());
        long count = addresses.countByUserId(actor.id());
        if (count >= 100) throw AddressException.invalid("Saved address limit reached");
        var address = new CustomerAddress(actor.id(), profile, count == 0, clock.instant());
        applyZone(address, zone);
        return addresses.saveAndFlush(address).view();
    }

    @Transactional
    public View edit(SessionPrincipal actor, UUID id, Edit input) {
        return editAddress(actor, id, input.profile(), input.version(), null);
    }

    @Transactional
    public View editWithZone(SessionPrincipal actor, UUID id, EditWithZone input) {
        return editAddress(actor, id, input.profile(), input.version(), input.zone());
    }

    private View editAddress(SessionPrincipal actor, UUID id, Profile profile, long version, ZoneChange zone) {
        journal.lockUser(actor.id());
        var address = owned(actor, id);
        address.touch(version, clock.instant());
        address.profile(profile);
        if (zone != null) applyZone(address, zone.deliveryZoneId());
        addresses.flush();
        return address.view();
    }

    @Transactional
    public void delete(SessionPrincipal actor, UUID id, VersionInput input) {
        journal.lockUser(actor.id());
        var address = owned(actor, id);
        address.checkVersion(input.version());
        addresses.delete(address);
        addresses.flush();
    }

    @Transactional
    public View selectDefault(SessionPrincipal actor, UUID id, VersionInput input) {
        journal.lockUser(actor.id());
        var address = owned(actor, id);
        var now = clock.instant();
        address.touch(input.version(), now);
        journal.clearDefault(actor.id(), id, now);
        address.selectDefault();
        addresses.flush();
        return address.view();
    }

    private CustomerAddress owned(SessionPrincipal actor, UUID id) {
        return addresses.findByIdAndUserId(id, actor.id()).orElseThrow(AddressException::missing);
    }

    @Transactional
    public View selectZone(SessionPrincipal actor, UUID id, ZoneSelection input) {
        journal.lockUser(actor.id());
        var address = owned(actor, id);
        address.touch(input.version(), clock.instant());
        applyZone(address, input.deliveryZoneId());
        addresses.flush();
        return address.view();
    }

    private void applyZone(CustomerAddress address, UUID zone) {
        if (zone != null) serviceability.requireActiveZone(zone);
        address.selectZone(zone);
    }
}
