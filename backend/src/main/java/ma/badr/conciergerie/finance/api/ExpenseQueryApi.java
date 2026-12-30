package ma.badr.conciergerie.finance.api;

import java.util.List;
import java.util.UUID;

/** The finance module's public interface for expenses. */
public interface ExpenseQueryApi {

    /**
     * Expenses that belong in the next statement for this property.
     *
     * <p>Selected by whether they have been counted, never by date. A receipt
     * handed in after a statement went out still lands in the following one
     * rather than being silently dropped, and nothing is counted twice.
     *
     * <p>Excludes anything still awaiting the owner or rejected by them.
     */
    List<ExpenseSummary> uncountedFor(UUID propertyId);

    /** Expenses waiting on the owner's decision. */
    List<ExpenseSummary> awaitingApproval(UUID propertyId);

    /** Everything recorded against one stay — the cost-per-stay figure. */
    List<ExpenseSummary> forBooking(UUID bookingId);
}
