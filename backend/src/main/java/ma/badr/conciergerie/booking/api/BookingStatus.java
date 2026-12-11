package ma.badr.conciergerie.booking.api;

/**
 * Only CONFIRMED and IN_PROGRESS block dates. Cancelling therefore frees the
 * dates with no extra code — the row simply leaves the exclusion constraint's
 * WHERE clause.
 */
public enum BookingStatus {

    CONFIRMED(true),
    IN_PROGRESS(true),
    COMPLETED(false),
    CANCELLED(false),
    /** Guest never arrived. Usually non-refundable, so unlike a cancellation
     *  there is still revenue and commission. */
    NO_SHOW(false);

    private final boolean blocksDates;

    BookingStatus(boolean blocksDates) {
        this.blocksDates = blocksDates;
    }

    public boolean blocksDates() {
        return blocksDates;
    }

    public boolean isTerminal() {
        return this == COMPLETED || this == CANCELLED || this == NO_SHOW;
    }
}
