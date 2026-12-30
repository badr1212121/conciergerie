package ma.badr.conciergerie.finance.internal;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import ma.badr.conciergerie.contract.api.ContractQueryApi;
import ma.badr.conciergerie.contract.api.ContractTerms;
import ma.badr.conciergerie.finance.api.ApprovalStatus;
import ma.badr.conciergerie.finance.api.ExpenseCategory;
import ma.badr.conciergerie.finance.api.ExpenseQueryApi;
import ma.badr.conciergerie.finance.api.ExpenseSummary;
import ma.badr.conciergerie.finance.api.PaidBy;
import ma.badr.conciergerie.shared.Money;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class ExpenseService implements ExpenseQueryApi {

    private static final List<ApprovalStatus> CHARGEABLE =
            List.of(ApprovalStatus.AUTO_APPROVED, ApprovalStatus.APPROVED);

    private final ExpenseRepository expenses;
    private final ContractQueryApi contracts;
    private final Clock clock;

    ExpenseService(ExpenseRepository expenses, ContractQueryApi contracts, Clock clock) {
        this.expenses = expenses;
        this.contracts = contracts;
        this.clock = clock;
    }

    /**
     * Records an expense and decides there and then whether the owner has to
     * be asked.
     *
     * <p>The limit comes from the contract in force on the day the money was
     * spent, not today's contract. If the limit changes in March, a February
     * expense is still judged by February's terms.
     */
    public RecordedExpense record(NewExpense request) {
        ContractTerms terms = contracts.termsFor(request.propertyId(), request.incurredOn())
                .orElseThrow(() -> new NoContractForExpenseException(
                        request.propertyId(), request.incurredOn()));

        Expense expense = Expense.record(
                request.propertyId(),
                request.bookingId(),
                request.vendorId(),
                request.category(),
                request.description(),
                request.amount(),
                request.incurredOn(),
                request.paidBy(),
                request.reimbursable(),
                request.receiptUrl(),
                terms.autoApproveLimit(),
                Instant.now(clock));

        expenses.save(expense);

        return new RecordedExpense(
                expense.id(),
                expense.approvalStatus(),
                terms.autoApproveLimit());
    }

    /** The owner accepts the charge. It now belongs in the next statement. */
    public void approve(UUID expenseId, String note) {
        require(expenseId).approve(Instant.now(clock), note);
    }

    /** The owner declines. It never enters a statement. */
    public void reject(UUID expenseId, String reason) {
        require(expenseId).reject(Instant.now(clock), reason);
    }

    public void attachReceipt(UUID expenseId, String url) {
        require(expenseId).attachReceipt(url);
    }

    /**
     * Marks expenses as counted in a statement.
     *
     * <p>Called in the same transaction that creates the statement. If the
     * statement were written and this were not, the same cleaning would be
     * charged to the owner twice.
     */
    public void attachToStatement(List<UUID> expenseIds, UUID statementId) {
        expenses.findAllById(expenseIds)
                .forEach(expense -> expense.attachTo(statementId));
    }

    @Override
    @Transactional(readOnly = true)
    public List<ExpenseSummary> uncountedFor(UUID propertyId) {
        return expenses.findUncounted(propertyId, CHARGEABLE).stream()
                .map(ExpenseService::toSummary)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ExpenseSummary> awaitingApproval(UUID propertyId) {
        return expenses.findByStatus(propertyId, ApprovalStatus.PENDING).stream()
                .map(ExpenseService::toSummary)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ExpenseSummary> forBooking(UUID bookingId) {
        return expenses.findByBookingIdOrderByIncurredOnAsc(bookingId).stream()
                .map(ExpenseService::toSummary)
                .toList();
    }

    /**
     * What the operator advanced and will recover, for the statement's
     * deduction line.
     */
    @Transactional(readOnly = true)
    public Money reimbursableTotal(UUID propertyId, Money.Currency currency) {
        return total(uncountedFor(propertyId).stream()
                .filter(ExpenseSummary::reducesOwnerNet)
                .toList(), currency);
    }

    /**
     * What the owner paid directly. Reported in the statement so they see the
     * property's full cost, but never deducted.
     */
    @Transactional(readOnly = true)
    public Money ownerPaidTotal(UUID propertyId, Money.Currency currency) {
        return total(expenses.findUncountedPaidBy(propertyId, PaidBy.OWNER).stream()
                .map(ExpenseService::toSummary)
                .toList(), currency);
    }

    private static Money total(List<ExpenseSummary> items, Money.Currency currency) {
        Money sum = Money.zero(currency);
        for (ExpenseSummary item : items) {
            sum = sum.plus(Money.of(item.amount(), currency));
        }
        return sum;
    }

    private Expense require(UUID expenseId) {
        return expenses.findById(expenseId)
                .orElseThrow(() -> new ExpenseNotFoundException(expenseId));
    }

    private static ExpenseSummary toSummary(Expense e) {
        return new ExpenseSummary(
                e.id(), e.propertyId(), e.bookingId(), e.category(), e.description(),
                e.amount().toDecimal(), e.amount().currency().name(), e.incurredOn(),
                e.paidBy(), e.isReimbursable(), e.approvalStatus(), e.receiptUrl());
    }

    /** An expense to record. Money arrives as {@link Money}, never a double. */
    public record NewExpense(
            UUID propertyId,
            UUID bookingId,
            UUID vendorId,
            ExpenseCategory category,
            String description,
            Money amount,
            LocalDate incurredOn,
            PaidBy paidBy,
            boolean reimbursable,
            String receiptUrl) {
    }

    /**
     * The outcome, carrying the limit that was applied — so the caller can
     * tell the operator why approval is needed rather than just that it is.
     */
    public record RecordedExpense(
            UUID id,
            ApprovalStatus approvalStatus,
            Money limitApplied) {

        public boolean needsOwnerApproval() {
            return approvalStatus == ApprovalStatus.PENDING;
        }
    }
}
