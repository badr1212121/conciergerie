package ma.badr.conciergerie.finance.internal;

import java.util.List;
import java.util.UUID;
import ma.badr.conciergerie.finance.api.ApprovalStatus;
import ma.badr.conciergerie.finance.api.PaidBy;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface ExpenseRepository extends JpaRepository<Expense, UUID> {

    /**
     * What goes into the next statement.
     *
     * <p>The filter is "has this been counted yet", not "when did it happen".
     * Filtering by date would drop a receipt handed in after its month closed;
     * filtering by statementId carries it into the next statement instead.
     *
     * <p>PENDING and REJECTED are excluded: the first is not yet the owner's
     * liability, the second never will be.
     */
    @Query("""
            SELECT e FROM Expense e
            WHERE e.propertyId = :propertyId
              AND e.statementId IS NULL
              AND e.approvalStatus IN :chargeable
            ORDER BY e.incurredOn, e.createdAt
            """)
    List<Expense> findUncounted(@Param("propertyId") UUID propertyId,
                                @Param("chargeable") List<ApprovalStatus> chargeable);

    @Query("""
            SELECT e FROM Expense e
            WHERE e.propertyId = :propertyId
              AND e.approvalStatus = :status
            ORDER BY e.incurredOn
            """)
    List<Expense> findByStatus(@Param("propertyId") UUID propertyId,
                               @Param("status") ApprovalStatus status);

    List<Expense> findByBookingIdOrderByIncurredOnAsc(UUID bookingId);

    @Query("""
            SELECT e FROM Expense e
            WHERE e.propertyId = :propertyId
              AND e.paidBy = :paidBy
              AND e.statementId IS NULL
            ORDER BY e.incurredOn
            """)
    List<Expense> findUncountedPaidBy(@Param("propertyId") UUID propertyId,
                                      @Param("paidBy") PaidBy paidBy);
}
