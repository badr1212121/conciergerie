package ma.badr.conciergerie.directory.internal;

import java.util.UUID;

public class OwnerNotFoundException extends RuntimeException {
    public OwnerNotFoundException(UUID id) {
        super("No owner with id " + id);
    }
}
