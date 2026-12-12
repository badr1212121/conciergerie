package ma.badr.conciergerie.directory.api;

import java.util.UUID;

public record OwnerSummary(
        UUID id,
        String fullName,
        String email,
        String phone) {
}
