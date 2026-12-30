package ma.badr.conciergerie.finance.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import ma.badr.conciergerie.finance.api.ApprovalStatus;
import ma.badr.conciergerie.finance.api.ExpenseCategory;
import ma.badr.conciergerie.finance.api.PaidBy;
import ma.badr.conciergerie.shared.Money;

/**
 * Money spent on a property.
 *
 * <p>Two independent questions decide what happens to it:
 *
 * <ul>
 *   <li><b>Who paid, and is it reimbursed?</b> The operator usually advances
 *       cleaning and small repairs and recovers them from the owner's net.
 *       Bills the owner pays directly appear in the statement for information
 *       and are never deducted — an owner does not reimburse themselves.</li>
 *   <li><b>Is it approved?</b> Below the contract's limit it passes; above it,
 *       the owner decides first. Otherwise a 3 800 DH repair would turn up in
 *       the monthly statement as a surprise, and surprises in someone else's
 *       money cost trust that an apology does not restore.</li>
 * </ul>
 */
@Entity
@Table(name = "expense")
public class Expense {

    @Id
    private UUID id;

    @Column(name = "property_id", nullable = false)
    private UUID propertyId;

    /** Set when the cost belongs to a specific stay; null for monthly bills. */
    @Column(name = "booking_id")
    private UUID bookingId;

    @Column(name = "vendor_id")
    private UUID vendorId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ExpenseCategory category;

    @Column(nullable = false)
    private String description;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 3)
    private Money.Currency currency;

    @Column(name = "incurred_on", nullable = false)
    private LocalDate incurredOn;

    @Enumerated(EnumType.STRING)
    @Column(name = "paid_by", nullable = false)
    private PaidBy paidBy;

    @Column(nullable = false)
    private boolean reimbursable;

    @Enumerated(EnumType.STRING)
    @Column(name = "approval_status", nullable = false)
    private ApprovalStatus approvalStatus;

    @Column(name = "approved_at")
    private Instant approvedAt;

    @Column(name = "approval_note")
    private String approvalNote;

    /** A photo of the receipt. Small feature, large effect on trust. */
    @Column(name = "receipt_url")
    private String receiptUrl;

    /**
     * Null until counted in a statement. Statement generation filters on this
     * rather than on a date, so a receipt handed in late still lands in the
     * next statement instead of vanishing, and nothing is counted twice.
     */
    @Column(name = "statement_id")
    private UUID statementId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Expense() {
        // for JPA
    }

    private Expense(UUID id, UUID propertyId, UUID bookingId, UUID vendorId,
                    ExpenseCategory category, String description, Money amount,
                    LocalDate incurredOn, PaidBy paidBy, boolean reimbursable,
                    ApprovalStatus approvalStatus, String receiptUrl,
                    Instant createdAt) {
        this.id = id;
        this.propertyId = propertyId;
        this.bookingId = bookingId;
        this.vendorId = vendorId;
        this.category = category;
        this.description = description;
        this.amount = amount.toDecimal();
        this.currency = amount.currency();
        this.incurredOn = incurredOn;
        this.paidBy = paidBy;
        this.reimbursable = reimbursable;
        this.approvalStatus = approvalStatus;
        this.receiptUrl = receiptUrl;
        this.createdAt = createdAt;
    }

    /**
     * Records an expense, deciding on the spot whether it needs the owner.
     *
     * @param autoApproveLimit from the property's contract
     */
    public static Expense record(UUID propertyId, UUID bookingId, UUID vendorId,
                                 ExpenseCategory category, String description,
                                 Money amount, LocalDate incurredOn,
                                 PaidBy paidBy, boolean reimbursable,
                                 String receiptUrl, Money autoApproveLimit,
                                 Instant now) {
        if (amount.isNegative() || amount.isZero()) {
            throw new IllegalArgumentException("amount must be positive");
        }
        if (paidBy == PaidBy.OWNER && reimbursable) {
            throw new IllegalArgumentException(
                    "an owner-paid expense cannot be reimbursable — "
                            + "the owner does not reimburse themselves");
        }

        // Only money the operator advanced and will recover needs approval.
        // What the owner spent themselves is theirs to decide.
        boolean needsApproval = paidBy == PaidBy.OPERATOR
                && reimbursable
                && amount.isGreaterThan(autoApproveLimit);

        return new Expense(UUID.randomUUID(), propertyId, bookingId, vendorId,
                category, description.trim(), amount, incurredOn, paidBy,
                reimbursable,
                needsApproval ? ApprovalStatus.PENDING : ApprovalStatus.AUTO_APPROVED,
                receiptUrl, now);
    }

    public UUID id() {
        return id;
    }

    public UUID propertyId() {
        return propertyId;
    }

    public UUID bookingId() {
        return bookingId;
    }

    public UUID vendorId() {
        return vendorId;
    }

    public ExpenseCategory category() {
        return category;
    }

    public String description() {
        return description;
    }

    public Money amount() {
        return Money.of(amount, currency);
    }

    public LocalDate incurredOn() {
        return incurredOn;
    }

    public PaidBy paidBy() {
        return paidBy;
    }

    public boolean isReimbursable() {
        return reimbursable;
    }

    public ApprovalStatus approvalStatus() {
        return approvalStatus;
    }

    public Instant approvedAt() {
        return approvedAt;
    }

    public String approvalNote() {
        return approvalNote;
    }

    public String receiptUrl() {
        return receiptUrl;
    }

    public UUID statementId() {
        return statementId;
    }

    public boolean isAwaitingApproval() {
        return approvalStatus == ApprovalStatus.PENDING;
    }

    /** Already counted in a statement, so it must never be counted again. */
    public boolean isCounted() {
        return statementId != null;
    }

    /** Deducted from the owner's net, as opposed to merely reported. */
    public boolean reducesOwnerNet() {
        return paidBy == PaidBy.OPERATOR
                && reimbursable
                && approvalStatus.isChargeable();
    }

    public void approve(Instant now, String note) {
        requirePending("approve");
        this.approvalStatus = ApprovalStatus.APPROVED;
        this.approvedAt = now;
        this.approvalNote = note;
    }

    public void reject(Instant now, String reason) {
        requirePending("reject");
        this.approvalStatus = ApprovalStatus.REJECTED;
        this.approvedAt = now;
        this.approvalNote = reason;
    }

    public void attachTo(UUID statementId) {
        if (this.statementId != null) {
            throw new IllegalStateException(
                    "expense %s is already in statement %s".formatted(id, this.statementId));
        }
        this.statementId = statementId;
    }

    public void attachReceipt(String url) {
        this.receiptUrl = url;
    }

    private void requirePending(String action) {
        if (approvalStatus != ApprovalStatus.PENDING) {
            throw new IllegalStateException(
                    "cannot %s an expense that is %s".formatted(action, approvalStatus));
        }
    }
}
