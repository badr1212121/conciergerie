package ma.badr.conciergerie.booking.internal;

import java.util.UUID;

public class BookingNotFoundException extends RuntimeException {
    public BookingNotFoundException(UUID id) {
        super("No booking with id " + id);
    }
}
