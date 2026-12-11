package ma.badr.conciergerie.booking.api;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** The booking module's public interface. */
public interface BookingQueryApi {

    /** Bookings that count as revenue for a period. */
    List<BookingSummary> revenueBookingsInPeriod(UUID propertyId,
                                                 LocalDate periodStart,
                                                 LocalDate periodEnd);

    long nightsSold(UUID propertyId, LocalDate periodStart, LocalDate periodEnd);

    boolean isAvailable(UUID propertyId, LocalDate checkIn, LocalDate checkOut);
}
