package ma.badr.conciergerie.booking.internal;

import java.util.UUID;

public class PropertyNotFoundException extends RuntimeException {
    public PropertyNotFoundException(UUID id) {
        super("No property with id " + id);
    }
}
