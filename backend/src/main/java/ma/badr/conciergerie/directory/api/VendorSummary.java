package ma.badr.conciergerie.directory.api;

import java.util.UUID;

public record VendorSummary(
        UUID id,
        String name,
        VendorType type,
        String phone,
        Integer rating,
        boolean active) {
}
