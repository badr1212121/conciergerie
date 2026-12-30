package ma.badr.conciergerie.directory.internal;

import java.util.UUID;

public class VendorNotFoundException extends RuntimeException {
    public VendorNotFoundException(UUID id) {
        super("No vendor with id " + id);
    }
}
