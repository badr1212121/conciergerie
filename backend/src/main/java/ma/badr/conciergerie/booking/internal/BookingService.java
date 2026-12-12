package ma.badr.conciergerie.booking.internal;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import ma.badr.conciergerie.booking.api.BookingOverlapException;
import ma.badr.conciergerie.booking.api.BookingQueryApi;
import ma.badr.conciergerie.booking.api.BookingSource;
import ma.badr.conciergerie.booking.api.BookingStatus;
import ma.badr.conciergerie.booking.api.BookingSummary;
import ma.badr.conciergerie.directory.api.DirectoryQueryApi;
import ma.badr.conciergerie.shared.DateRange;
import ma.badr.conciergerie.shared.Money;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class BookingService implements BookingQueryApi {

    /** The statuses that represent money earned in a period. */
    private static final List<BookingStatus> REVENUE_STATUSES = List.of(
            BookingStatus.COMPLETED,
            BookingStatus.IN_PROGRESS,
            BookingStatus.NO_SHOW);

    private final BookingRepository bookings;
    private final AvailabilityRepository availability;
    private final DirectoryQueryApi directory;
    private final Clock clock;

    BookingService(BookingRepository bookings,
                   AvailabilityRepository availability,
                   DirectoryQueryApi directory,
                   Clock clock) {
        this.bookings = bookings;
        this.availability = availability;
        this.directory = directory;
        this.clock = clock;
    }

    /**
     * Records a booking.
     *
     * <p>Availability is checked twice, deliberately. The query gives the
     * operator a useful message naming the conflicting stay. The database
     * constraint guarantees correctness even when another request inserts a
     * booking microseconds later — a check alone cannot do that.
     */
    public UUID confirm(NewBooking request) {
        if (!directory.propertyExists(request.propertyId())) {
            throw new PropertyNotFoundException(request.propertyId());
        }

        DateRange stay = DateRange.of(request.checkIn(), request.checkOut());

        availability.findConflict(request.propertyId(), stay.start(), stay.end())
                .ifPresent(conflict -> {
                    throw new BookingOverlapException(
                            request.propertyId(), stay.start(), stay.end(),
                            conflict.id(), conflict.checkIn(), conflict.checkOut(),
                            conflict.guestName());
                });

        Booking booking = Booking.confirm(
                request.propertyId(), stay,
                request.guestName(), request.guestPhone(), request.guestEmail(),
                request.guestCount(),
                request.gross(), request.platformFee(), request.cleaningFee(),
                request.source(), request.externalRef(), request.notes(),
                Instant.now(clock));

        try {
            return bookings.saveAndFlush(booking).id();
        } catch (DataIntegrityViolationException e) {
            // Another request won the race between the check above and here.
            if (isOverlapViolation(e)) {
                throw new BookingOverlapException(
                        request.propertyId(), stay.start(), stay.end());
            }
            throw e;
        }
    }

    public void cancel(UUID bookingId, String reason) {
        Booking booking = require(bookingId);
        booking.cancel(Instant.now(clock), reason);
    }

    public void markNoShow(UUID bookingId) {
        require(bookingId).markNoShow(Instant.now(clock));
    }

    public void checkIn(UUID bookingId) {
        require(bookingId).checkInGuest();
    }

    public void checkOut(UUID bookingId) {
        require(bookingId).checkOutGuest();
    }

    @Override
    @Transactional(readOnly = true)
    public List<BookingSummary> revenueBookingsInPeriod(UUID propertyId,
                                                        LocalDate periodStart,
                                                        LocalDate periodEnd) {
        return bookings.findInPeriod(propertyId, periodStart, periodEnd, REVENUE_STATUSES)
                .stream()
                .map(BookingService::toSummary)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public long nightsSold(UUID propertyId, LocalDate periodStart, LocalDate periodEnd) {
        return availability.nightsSold(propertyId, periodStart, periodEnd);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isAvailable(UUID propertyId, LocalDate checkIn, LocalDate checkOut) {
        return !availability.hasOverlap(propertyId, checkIn, checkOut);
    }

    @Transactional(readOnly = true)
    public List<BookingSummary> forProperty(UUID propertyId) {
        return bookings.findByPropertyIdOrderByCheckInAsc(propertyId).stream()
                .map(BookingService::toSummary)
                .toList();
    }

    private Booking require(UUID bookingId) {
        return bookings.findById(bookingId)
                .orElseThrow(() -> new BookingNotFoundException(bookingId));
    }

    /**
     * Matches on the constraint name, not the message text — an unnamed
     * constraint gets a random name and becomes impossible to distinguish
     * from any other integrity violation.
     */
    private static boolean isOverlapViolation(DataIntegrityViolationException e) {
        String message = e.getMostSpecificCause().getMessage();
        return message != null && message.contains("booking_no_overlap");
    }

    private static BookingSummary toSummary(Booking b) {
        return new BookingSummary(
                b.id(), b.propertyId(), b.checkIn(), b.checkOut(), b.nights(),
                b.guestName(), b.guestCount(),
                b.gross().toDecimal(), b.platformFee().toDecimal(),
                b.cleaningFee().toDecimal(), b.gross().currency().name(),
                b.source(), b.status());
    }

    /** A booking request. Money arrives as {@link Money}, never as a double. */
    public record NewBooking(
            UUID propertyId,
            LocalDate checkIn,
            LocalDate checkOut,
            String guestName,
            String guestPhone,
            String guestEmail,
            int guestCount,
            Money gross,
            Money platformFee,
            Money cleaningFee,
            BookingSource source,
            String externalRef,
            String notes) {
    }
}
