package ma.badr.conciergerie.finance.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** What other modules see of an expense. */
public record ExpenseSummary(
        UUID id,
        UUID propertyId,
        UUID bookingId,
        ExpenseCategory category,
        String description,
        BigDecimal amount,
        String currency,
        LocalDate incurredOn,
        PaidBy paidBy,
        boolean reimbursable,
        ApprovalStatus approvalStatus,
        String receiptUrl) {

    /** Deducted from the owner's net, rather than merely reported to them. */
    public boolean reducesOwnerNet() {
        return paidBy == PaidBy.OPERATOR && reimbursable && approvalStatus.isChargeable();
    }
}
