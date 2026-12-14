package ma.badr.conciergerie.booking.domain;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import ma.badr.conciergerie.booking.api.BookingStatus;

/**
 * Which status changes are legal.
 *
 * <p>Kept separate from the entity and free of any framework, so the whole
 * state machine can be exercised in a unit test without a database.
 *
 * <pre>
 *   CONFIRMED -> IN_PROGRESS -> COMPLETED
 *   CONFIRMED -> CANCELLED
 *   CONFIRMED -> NO_SHOW
 * </pre>
 *
 * <p>COMPLETED, CANCELLED and NO_SHOW are terminal. A guest who wants to come
 * back makes a new booking; a cancelled stay is never resurrected, because the
 * dates may since have been sold to someone else.
 */
public final class BookingTransitions {

    private static final Map<BookingStatus, Set<BookingStatus>> ALLOWED = Map.of(
            BookingStatus.CONFIRMED, EnumSet.of(
                    BookingStatus.IN_PROGRESS,
                    BookingStatus.CANCELLED,
                    BookingStatus.NO_SHOW),
            // The guest is inside. You cannot cancel a stay in progress —
            // it either finishes or it was never a cancellation.
            BookingStatus.IN_PROGRESS, EnumSet.of(
                    BookingStatus.COMPLETED),
            BookingStatus.COMPLETED, EnumSet.noneOf(BookingStatus.class),
            BookingStatus.CANCELLED, EnumSet.noneOf(BookingStatus.class),
            BookingStatus.NO_SHOW, EnumSet.noneOf(BookingStatus.class));

    private BookingTransitions() {
    }

    public static boolean isAllowed(BookingStatus from, BookingStatus to) {
        return ALLOWED.getOrDefault(from, Set.of()).contains(to);
    }

    public static void require(BookingStatus from, BookingStatus to) {
        if (!isAllowed(from, to)) {
            throw new IllegalBookingTransitionException(from, to);
        }
    }

    public static Set<BookingStatus> allowedFrom(BookingStatus from) {
        return ALLOWED.getOrDefault(from, Set.of());
    }

    public static class IllegalBookingTransitionException extends RuntimeException {

        private final BookingStatus from;
        private final BookingStatus to;

        public IllegalBookingTransitionException(BookingStatus from, BookingStatus to) {
            super("Cannot move a booking from %s to %s".formatted(from, to));
            this.from = from;
            this.to = to;
        }

        public BookingStatus from() {
            return from;
        }

        public BookingStatus to() {
            return to;
        }
    }
}
