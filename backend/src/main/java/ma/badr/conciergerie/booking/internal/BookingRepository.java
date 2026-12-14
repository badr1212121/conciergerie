package ma.badr.conciergerie.booking.internal;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import ma.badr.conciergerie.booking.api.BookingStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface BookingRepository extends JpaRepository<Booking, UUID> {

    List<Booking> findByPropertyIdOrderByCheckInAsc(UUID propertyId);

    /**
     * Bookings whose stay falls in the period. Half-open on both sides, the
     * same comparison the overlap constraint uses.
     */
    @Query("""
            SELECT b FROM Booking b
            WHERE b.propertyId = :propertyId
              AND b.status IN :statuses
              AND b.checkIn  < :periodEnd
              AND b.checkOut > :periodStart
            ORDER BY b.checkIn
            """)
    List<Booking> findInPeriod(@Param("propertyId") UUID propertyId,
                               @Param("periodStart") LocalDate periodStart,
                               @Param("periodEnd") LocalDate periodEnd,
                               @Param("statuses") List<BookingStatus> statuses);

    /**
     * Explicit queries rather than derived names: Spring Data parses
     * "findByStatusAndCheckIn" as status AND check ... In, because "In" is a
     * keyword. Property names that contain keywords have to be spelled out.
     */
    @Query("SELECT b FROM Booking b WHERE b.status = :status AND b.checkIn = :date")
    List<Booking> findArrivingOn(@Param("status") BookingStatus status,
                                 @Param("date") LocalDate date);

    @Query("SELECT b FROM Booking b WHERE b.status = :status AND b.checkOut = :date")
    List<Booking> findDepartingOn(@Param("status") BookingStatus status,
                                  @Param("date") LocalDate date);
}
