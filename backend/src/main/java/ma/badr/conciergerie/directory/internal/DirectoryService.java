package ma.badr.conciergerie.directory.internal;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import ma.badr.conciergerie.directory.api.DirectoryQueryApi;
import ma.badr.conciergerie.directory.api.OwnerSummary;
import ma.badr.conciergerie.directory.api.PropertyStatus;
import ma.badr.conciergerie.directory.api.PropertySummary;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class DirectoryService implements DirectoryQueryApi {

    private final OwnerRepository owners;
    private final PropertyRepository properties;
    private final Clock clock;

    DirectoryService(OwnerRepository owners, PropertyRepository properties, Clock clock) {
        this.owners = owners;
        this.properties = properties;
        this.clock = clock;
    }

    public UUID registerOwner(String fullName, String phone, String email, String city) {
        Owner owner = Owner.create(fullName, phone, email, city, Instant.now(clock));
        return owners.save(owner).id();
    }

    public UUID registerProperty(UUID ownerId, String name, String address, String district,
                                 String city, int capacity, Integer bedrooms) {
        if (!owners.existsById(ownerId)) {
            throw new OwnerNotFoundException(ownerId);
        }
        Property property = Property.create(ownerId, name, address, district, city,
                capacity, bedrooms, Instant.now(clock));
        return properties.save(property).id();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<PropertySummary> findProperty(UUID propertyId) {
        return properties.findById(propertyId).map(DirectoryService::toSummary);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<OwnerSummary> findOwner(UUID ownerId) {
        return owners.findById(ownerId).map(DirectoryService::toSummary);
    }

    @Override
    @Transactional(readOnly = true)
    public List<PropertySummary> activeProperties() {
        return properties.findByStatusOrderByNameAsc(PropertyStatus.ACTIVE).stream()
                .map(DirectoryService::toSummary)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public boolean propertyExists(UUID propertyId) {
        return properties.existsById(propertyId);
    }

    @Transactional(readOnly = true)
    public List<PropertySummary> propertiesOf(UUID ownerId) {
        return properties.findByOwnerIdOrderByNameAsc(ownerId).stream()
                .map(DirectoryService::toSummary)
                .toList();
    }

    private static PropertySummary toSummary(Property p) {
        return new PropertySummary(p.id(), p.ownerId(), p.name(), p.district(),
                p.city(), p.capacity(), p.status());
    }

    private static OwnerSummary toSummary(Owner o) {
        return new OwnerSummary(o.id(), o.fullName(), o.email(), o.phone());
    }
}
