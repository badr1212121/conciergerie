package ma.badr.conciergerie.booking.internal;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Availability, in plain SQL.
 *
 * <p>JPA is fine for ordinary CRUD, but this is the one query where being
 * wrong means two guests in one apartment. It is written out so it can be
 * read, EXPLAINed and reasoned about rather than inferred from a method name.
 *
 * <p>Note this is only the *user experience* half. The guarantee lives in the
 * database constraint: between this check and the INSERT, another request can
 * slip in, and only the constraint stops it.
 */
@Repository
public class AvailabilityRepository {

    private final JdbcClient jdbc;

    AvailabilityRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Two ranges overlap unless one ends before the other starts. Negating
     * that gives exactly two comparisons — no BETWEEN, no OR chains.
     *
     * <p>EXISTS rather than COUNT(*): we only want to know whether there is
     * one, and EXISTS stops at the first match.
     */
    public boolean hasOverlap(UUID propertyId, LocalDate checkIn, LocalDate checkOut) {
        return Boolean.TRUE.equals(jdbc.sql("""
                SELECT EXISTS (
                    SELECT 1
                    FROM booking
                    WHERE property_id = :propertyId
                      AND status IN ('CONFIRMED', 'IN_PROGRESS')
                      AND check_in  < :checkOut
                      AND check_out > :checkIn
                )
                """)
                .param("propertyId", propertyId)
                .param("checkIn", checkIn)
                .param("checkOut", checkOut)
                .query(Boolean.class)
                .single());
    }

    /**
     * The conflicting booking, so the error can say which one blocks the
     * dates instead of just "unavailable" (F33).
     */
    public Optional<ConflictingBooking> findConflict(UUID propertyId, LocalDate checkIn,
                                                     LocalDate checkOut) {
        return jdbc.sql("""
                SELECT id, check_in, check_out, guest_name
                FROM booking
                WHERE property_id = :propertyId
                  AND status IN ('CONFIRMED', 'IN_PROGRESS')
                  AND check_in  < :checkOut
                  AND check_out > :checkIn
                ORDER BY check_in
                LIMIT 1
                """)
                .param("propertyId", propertyId)
                .param("checkIn", checkIn)
                .param("checkOut", checkOut)
                .query((rs, rowNum) -> new ConflictingBooking(
                        rs.getObject("id", UUID.class),
                        rs.getObject("check_in", LocalDate.class),
                        rs.getObject("check_out", LocalDate.class),
                        rs.getString("guest_name")))
                .optional();
    }

    /** Nights sold in a period — the numerator of the occupancy rate. */
    public long nightsSold(UUID propertyId, LocalDate periodStart, LocalDate periodEnd) {
        Long nights = jdbc.sql("""
                SELECT COALESCE(SUM(
                    LEAST(check_out, :periodEnd) - GREATEST(check_in, :periodStart)
                ), 0)
                FROM booking
                WHERE property_id = :propertyId
                  AND status IN ('COMPLETED', 'IN_PROGRESS', 'NO_SHOW')
                  AND check_in  < :periodEnd
                  AND check_out > :periodStart
                """)
                .param("propertyId", propertyId)
                .param("periodStart", periodStart)
                .param("periodEnd", periodEnd)
                .query(Long.class)
                .single();
        return nights == null ? 0L : nights;
    }

    public record ConflictingBooking(
            UUID id,
            LocalDate checkIn,
            LocalDate checkOut,
            String guestName) {
    }
}
