package ma.badr.conciergerie.directory.api;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The directory module's public interface. Other modules ask through this;
 * they never touch directory's tables or entities.
 */
public interface DirectoryQueryApi {

    Optional<PropertySummary> findProperty(UUID propertyId);

    Optional<OwnerSummary> findOwner(UUID ownerId);

    List<PropertySummary> activeProperties();

    boolean propertyExists(UUID propertyId);
}
