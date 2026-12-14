package ma.badr.conciergerie.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
import ma.badr.conciergerie.IntegrationTest;
import ma.badr.conciergerie.booking.api.BookingOverlapException;
import ma.badr.conciergerie.booking.api.BookingSource;
import ma.badr.conciergerie.booking.internal.BookingService;
import ma.badr.conciergerie.booking.internal.BookingService.NewBooking;
import ma.badr.conciergerie.directory.internal.DirectoryService;
import ma.badr.conciergerie.shared.Money;
import ma.badr.conciergerie.shared.Money.Currency;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * The rule the whole system rests on: two guests can never hold the same
 * apartment on the same night.
 */
class BookingOverlapIntegrationTest extends IntegrationTest {

    @Autowired
    private BookingService bookings;

    @Autowired
    private DirectoryService directory;

    @Autowired
    private DataSource dataSource;

    private UUID propertyId;

    @BeforeEach
    void setUp() {
        UUID ownerId = directory.registerOwner(
                "Badr Benkarroume", "+212688400757", null, "Marrakech");
        propertyId = directory.registerProperty(
                ownerId, "Riad Zitoun — Appart 2", "Derb Sidi Bouloukat",
                "Médina", "Marrakech", 4, 2);
    }

    @Test
    @DisplayName("the migration really created the exclusion constraint")
    void theConstraintExists() {
        // Everything below relies on this. If a future migration drops it,
        // the failure should be this assertion rather than a double booking
        // discovered by a guest standing outside the apartment.
        Integer present = new JdbcTemplate(dataSource).queryForObject("""
                SELECT count(*)
                FROM pg_constraint
                WHERE conname = 'booking_no_overlap'
                  AND contype = 'x'
                """, Integer.class);

        assertThat(present).isEqualTo(1);
    }

    @Test
    void recordsABooking() {
        UUID id = bookings.confirm(booking("2026-12-10", "2026-12-15", "Marie Dupont"));

        assertThat(bookings.forProperty(propertyId))
                .singleElement()
                .satisfies(b -> {
                    assertThat(b.id()).isEqualTo(id);
                    assertThat(b.nights()).isEqualTo(5);
                });
    }

    @Test
    @DisplayName("an overlapping booking is rejected, naming the conflict")
    void rejectsAnOverlap() {
        bookings.confirm(booking("2026-12-10", "2026-12-15", "Marie Dupont"));

        assertThatThrownBy(() ->
                bookings.confirm(booking("2026-12-12", "2026-12-17", "Hans Müller")))
                .isInstanceOf(BookingOverlapException.class)
                .satisfies(e -> {
                    BookingOverlapException overlap = (BookingOverlapException) e;
                    assertThat(overlap.conflictingGuestName()).isEqualTo("Marie Dupont");
                    assertThat(overlap.conflictingCheckIn())
                            .isEqualTo(LocalDate.of(2026, 12, 10));
                });
    }

    @Test
    @DisplayName("one leaves at 11:00, the next arrives at 15:00 — same day, no conflict")
    void allowsASameDayTurnover() {
        bookings.confirm(booking("2026-12-10", "2026-12-15", "Marie Dupont"));

        bookings.confirm(booking("2026-12-15", "2026-12-20", "Hans Müller"));

        assertThat(bookings.forProperty(propertyId)).hasSize(2);
    }

    @Test
    @DisplayName("cancelling frees the dates with no extra code")
    void cancellationReleasesTheDates() {
        UUID first = bookings.confirm(booking("2026-12-10", "2026-12-15", "Marie Dupont"));

        bookings.cancel(first, "Guest changed plans");

        // The row leaves the constraint predicate, so the dates are available.
        UUID second = bookings.confirm(booking("2026-12-10", "2026-12-15", "Hans Müller"));

        assertThat(second).isNotNull();
    }

    @Test
    @DisplayName("a completed stay no longer blocks its dates")
    void completedStaysDoNotBlock() {
        UUID id = bookings.confirm(booking("2026-12-10", "2026-12-15", "Marie Dupont"));
        bookings.checkIn(id);
        bookings.checkOut(id);

        UUID later = bookings.confirm(booking("2026-12-10", "2026-12-15", "Hans Müller"));

        assertThat(later).isNotNull();
    }

    @Test
    void availabilityReflectsExistingBookings() {
        bookings.confirm(booking("2026-12-10", "2026-12-15", "Marie Dupont"));

        assertThat(bookings.isAvailable(propertyId,
                LocalDate.of(2026, 12, 12), LocalDate.of(2026, 12, 14))).isFalse();
        assertThat(bookings.isAvailable(propertyId,
                LocalDate.of(2026, 12, 15), LocalDate.of(2026, 12, 20))).isTrue();
        assertThat(bookings.isAvailable(propertyId,
                LocalDate.of(2026, 12, 5), LocalDate.of(2026, 12, 10))).isTrue();
    }

    @Test
    void countsNightsSoldInAPeriod() {
        UUID a = bookings.confirm(booking("2026-12-03", "2026-12-07", "Guest A"));
        UUID b = bookings.confirm(booking("2026-12-12", "2026-12-15", "Guest B"));
        complete(a);
        complete(b);

        long nights = bookings.nightsSold(propertyId,
                LocalDate.of(2026, 12, 1), LocalDate.of(2027, 1, 1));

        assertThat(nights).isEqualTo(7);   // 4 + 3
    }

    @Test
    @DisplayName("a stay spanning month end counts only its nights inside the period")
    void nightsAreClippedToThePeriod() {
        UUID id = bookings.confirm(booking("2026-11-28", "2026-12-04", "Guest"));
        complete(id);

        long november = bookings.nightsSold(propertyId,
                LocalDate.of(2026, 11, 1), LocalDate.of(2026, 12, 1));
        long december = bookings.nightsSold(propertyId,
                LocalDate.of(2026, 12, 1), LocalDate.of(2027, 1, 1));

        assertThat(november).isEqualTo(3);   // 28, 29, 30
        assertThat(december).isEqualTo(3);   // 1, 2, 3
    }

    /**
     * The test that justifies choosing PostgreSQL.
     *
     * <p>Both threads check availability before either inserts, so both see a
     * free apartment. Only the database constraint can stop the second one —
     * application logic alone cannot, because the check and the insert are not
     * atomic.
     */
    @Test
    @DisplayName("two simultaneous bookings for the same dates: exactly one wins")
    void concurrentBookingsOfTheSameDates() throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);

        Callable<Boolean> attempt = () -> {
            start.await();
            try {
                bookings.confirm(booking("2026-12-10", "2026-12-15", "Racing guest"));
                return true;
            } catch (BookingOverlapException e) {
                return false;
            }
        };

        try {
            Future<Boolean> first = pool.submit(attempt);
            Future<Boolean> second = pool.submit(attempt);
            start.countDown();

            List<Boolean> outcomes = List.of(
                    first.get(30, TimeUnit.SECONDS),
                    second.get(30, TimeUnit.SECONDS));

            assertThat(outcomes.stream().filter(Boolean::booleanValue).count())
                    .as("exactly one booking should succeed")
                    .isEqualTo(1);
            assertThat(bookings.forProperty(propertyId)).hasSize(1);
        } finally {
            pool.shutdownNow();
        }
    }

    private void complete(UUID bookingId) {
        bookings.checkIn(bookingId);
        bookings.checkOut(bookingId);
    }

    private NewBooking booking(String checkIn, String checkOut, String guest) {
        return new NewBooking(
                propertyId,
                LocalDate.parse(checkIn),
                LocalDate.parse(checkOut),
                guest, null, null, 2,
                Money.ofDirhams("3500.00"),
                Money.ofDirhams("105.00"),
                Money.zero(Currency.MAD),
                BookingSource.AIRBNB,
                null, null);
    }
}
