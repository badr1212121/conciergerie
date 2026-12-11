package ma.badr.conciergerie.shared;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

/**
 * A half-open date range: {@code [start, end)} — start included, end excluded.
 *
 * <p>This matches how a rental actually works. A guest checking out on the 15th
 * at 11:00 and another checking in on the 15th at 15:00 do not conflict, so the
 * checkout day belongs to nobody.
 *
 * <p>It also makes night counting honest: 10 to 15 is five nights, with no +1
 * or -1 anywhere.
 */
public record DateRange(LocalDate start, LocalDate end) {

    public DateRange {
        Objects.requireNonNull(start, "start is required");
        Objects.requireNonNull(end, "end is required");
        if (!end.isAfter(start)) {
            throw new IllegalArgumentException(
                    "end (%s) must be after start (%s)".formatted(end, start));
        }
    }

    public static DateRange of(LocalDate start, LocalDate end) {
        return new DateRange(start, end);
    }

    /** Nights covered. {@code [10, 15)} is 5. */
    public long nights() {
        return ChronoUnit.DAYS.between(start, end);
    }

    /**
     * Two ranges overlap unless one ends before the other starts.
     *
     * <p>Negating that gives exactly two comparisons — the same condition the
     * database constraint enforces:
     * <pre>
     *   check_in &lt; :requestedCheckOut AND check_out &gt; :requestedCheckIn
     * </pre>
     */
    public boolean overlaps(DateRange other) {
        return start.isBefore(other.end) && end.isAfter(other.start);
    }

    /** The end date is excluded, so {@code contains(end)} is false. */
    public boolean contains(LocalDate date) {
        return !date.isBefore(start) && date.isBefore(end);
    }

    @Override
    public String toString() {
        return "[%s, %s)".formatted(start, end);
    }
}
