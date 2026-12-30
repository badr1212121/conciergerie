package ma.badr.conciergerie.finance.api;

/**
 * Whether an expense may be charged to the owner.
 *
 * <p>Only AUTO_APPROVED and APPROVED ever reach a statement. Without the
 * threshold every 50 DH of soap would need a conversation; without the
 * approval step a 3 800 DH repair would appear in the statement as a surprise,
 * and surprises in someone else's money cost trust.
 */
public enum ApprovalStatus {

    /** Under the contract's limit — no question asked. */
    AUTO_APPROVED,

    /** Over the limit, waiting on the owner. */
    PENDING,

    APPROVED,

    /** The owner said no. Never enters a statement. */
    REJECTED;

    public boolean isChargeable() {
        return this == AUTO_APPROVED || this == APPROVED;
    }
}
