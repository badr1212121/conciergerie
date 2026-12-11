package ma.badr.conciergerie.directory.api;

import java.util.UUID;

/**
 * What other modules see of a property. A DTO, not the entity — otherwise
 * finance could reach in and mutate directory's logic.
 */
public record PropertySummary(
        UUID id,
        UUID ownerId,
        String name,
        String district,
        String city,
        int capacity,
        PropertyStatus status) {
}
