package ma.badr.conciergerie.booking.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * What other modules see of a booking. Finance reads these to build a
 * statement; it never touches the booking table.
 */
public record BookingSummary(
        UUID id,
        UUID propertyId,
        LocalDate checkIn,
        LocalDate checkOut,
        long nights,
        String guestName,
        int guestCount,
        BigDecimal grossAmount,
        BigDecimal platformFee,
        BigDecimal cleaningFee,
        String currency,
        BookingSource source,
        BookingStatus status) {
}
