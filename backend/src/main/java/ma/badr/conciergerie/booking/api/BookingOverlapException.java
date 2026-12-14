package ma.badr.conciergerie.booking.api;

import java.time.LocalDate;
import java.util.UUID;

/**
 * The requested dates collide with an existing booking.
 *
 * <p>Carries the conflicting booking so the operator is told *which* stay is
 * in the way, not merely that something is (F33).
 */
public class BookingOverlapException extends RuntimeException {

    private final UUID propertyId;
    private final LocalDate requestedCheckIn;
    private final LocalDate requestedCheckOut;
    private final UUID conflictingBookingId;
    private final LocalDate conflictingCheckIn;
    private final LocalDate conflictingCheckOut;
    private final String conflictingGuestName;

    public BookingOverlapException(UUID propertyId,
                                   LocalDate requestedCheckIn,
                                   LocalDate requestedCheckOut,
                                   UUID conflictingBookingId,
                                   LocalDate conflictingCheckIn,
                                   LocalDate conflictingCheckOut,
                                   String conflictingGuestName) {
        super("Dates %s to %s are not available: booking %s (%s to %s) already exists"
                .formatted(requestedCheckIn, requestedCheckOut, conflictingBookingId,
                        conflictingCheckIn, conflictingCheckOut));
        this.propertyId = propertyId;
        this.requestedCheckIn = requestedCheckIn;
        this.requestedCheckOut = requestedCheckOut;
        this.conflictingBookingId = conflictingBookingId;
        this.conflictingCheckIn = conflictingCheckIn;
        this.conflictingCheckOut = conflictingCheckOut;
        this.conflictingGuestName = conflictingGuestName;
    }

    /** When the database rejected it and the conflicting row is unknown. */
    public BookingOverlapException(UUID propertyId, LocalDate checkIn, LocalDate checkOut) {
        this(propertyId, checkIn, checkOut, null, null, null, null);
    }

    public UUID propertyId() {
        return propertyId;
    }

    public LocalDate requestedCheckIn() {
        return requestedCheckIn;
    }

    public LocalDate requestedCheckOut() {
        return requestedCheckOut;
    }

    public UUID conflictingBookingId() {
        return conflictingBookingId;
    }

    public LocalDate conflictingCheckIn() {
        return conflictingCheckIn;
    }

    public LocalDate conflictingCheckOut() {
        return conflictingCheckOut;
    }

    public String conflictingGuestName() {
        return conflictingGuestName;
    }
}
