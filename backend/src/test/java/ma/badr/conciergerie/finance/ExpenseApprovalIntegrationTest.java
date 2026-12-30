package ma.badr.conciergerie.finance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.UUID;
import javax.sql.DataSource;
import ma.badr.conciergerie.IntegrationTest;
import ma.badr.conciergerie.directory.api.VendorType;
import ma.badr.conciergerie.directory.internal.DirectoryService;
import ma.badr.conciergerie.finance.api.ApprovalStatus;
import ma.badr.conciergerie.finance.api.ExpenseCategory;
import ma.badr.conciergerie.finance.api.ExpenseSummary;
import ma.badr.conciergerie.finance.api.PaidBy;
import ma.badr.conciergerie.finance.internal.ExpenseService;
import ma.badr.conciergerie.finance.internal.ExpenseService.NewExpense;
import ma.badr.conciergerie.finance.internal.ExpenseService.RecordedExpense;
import ma.badr.conciergerie.shared.Money;
import ma.badr.conciergerie.shared.Money.Currency;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * The approval threshold, which is what lets the operator work without asking
 * about every 50 DH of soap while still never surprising the owner with a
 * 3 800 DH repair in their monthly statement.
 */
class ExpenseApprovalIntegrationTest extends IntegrationTest {

    private static final LocalDate DECEMBER = LocalDate.of(2026, 12, 15);

    @Autowired
    private ExpenseService expenses;

    @Autowired
    private DirectoryService directory;

    @Autowired
    private DataSource dataSource;

    private UUID propertyId;
    private UUID cleanerId;

    @BeforeEach
    void setUp() {
        UUID ownerId = directory.registerOwner(
                "Mohamed", "+33612345678", "mohamed@example.fr", "Paris");
        propertyId = directory.registerProperty(
                ownerId, "Riad Zitoun — Appart 2", "Derb Sidi Bouloukat",
                "Médina", "Marrakech", 4, 2);
        cleanerId = directory.registerVendor(
                "Fatima — ménage", VendorType.CLEANING, "+212600000001", null);

        // 18% commission, 500 DH approval limit — the contract in force.
        contract("2026-01-01", null, "0.1800", "500.00");
    }

    // ---- The success criterion for this phase -------------------------------

    @Test
    @DisplayName("300 DH cleaning passes without asking, and reaches the statement")
    void anExpenseUnderTheLimitPasses() {
        RecordedExpense recorded = expenses.record(cleaning("300.00"));

        assertThat(recorded.approvalStatus()).isEqualTo(ApprovalStatus.AUTO_APPROVED);
        assertThat(recorded.needsOwnerApproval()).isFalse();

        assertThat(expenses.uncountedFor(propertyId))
                .singleElement()
                .satisfies(e -> {
                    assertThat(e.amount()).isEqualByComparingTo("300.00");
                    assertThat(e.reducesOwnerNet()).isTrue();
                });
    }

    @Test
    @DisplayName("3 800 DH repair waits for the owner, and stays out of the statement")
    void anExpenseOverTheLimitWaits() {
        RecordedExpense recorded = expenses.record(waterHeater("3800.00"));

        assertThat(recorded.approvalStatus()).isEqualTo(ApprovalStatus.PENDING);
        assertThat(recorded.needsOwnerApproval()).isTrue();
        assertThat(recorded.limitApplied()).isEqualTo(Money.ofDirhams("500.00"));

        assertThat(expenses.uncountedFor(propertyId))
                .as("a pending expense is not yet the owner's liability")
                .isEmpty();

        assertThat(expenses.awaitingApproval(propertyId)).hasSize(1);
    }

    // ---- What happens after the owner decides -------------------------------

    @Test
    @DisplayName("once approved, it joins the next statement")
    void approvalLetsItThrough() {
        RecordedExpense recorded = expenses.record(waterHeater("3800.00"));

        expenses.approve(recorded.id(), "Accepté, à remplacer avant l'arrivée du 20");

        assertThat(expenses.uncountedFor(propertyId))
                .singleElement()
                .satisfies(e -> assertThat(e.approvalStatus())
                        .isEqualTo(ApprovalStatus.APPROVED));
        assertThat(expenses.awaitingApproval(propertyId)).isEmpty();
    }

    @Test
    @DisplayName("a rejected expense never enters a statement")
    void rejectionKeepsItOutForever() {
        RecordedExpense recorded = expenses.record(waterHeater("3800.00"));

        expenses.reject(recorded.id(), "Trop cher, j'ai un plombier à 2 500");

        assertThat(expenses.uncountedFor(propertyId)).isEmpty();
        assertThat(expenses.awaitingApproval(propertyId)).isEmpty();
    }

    @Test
    void anAlreadyDecidedExpenseCannotBeDecidedAgain() {
        RecordedExpense recorded = expenses.record(waterHeater("3800.00"));
        expenses.approve(recorded.id(), null);

        assertThatThrownBy(() -> expenses.reject(recorded.id(), "changed my mind"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("APPROVED");
    }

    @Test
    @DisplayName("exactly at the limit is under it — 500 DH passes")
    void theLimitIsInclusive() {
        RecordedExpense recorded = expenses.record(cleaning("500.00"));

        assertThat(recorded.approvalStatus()).isEqualTo(ApprovalStatus.AUTO_APPROVED);
    }

    // ---- Who pays, and who bears it -----------------------------------------

    @Test
    @DisplayName("a bill the owner paid is reported but never deducted")
    void ownerPaidExpensesAreInformationOnly() {
        expenses.record(new NewExpense(
                propertyId, null, null,
                ExpenseCategory.UTILITIES, "Facture ONEE — décembre",
                Money.ofDirhams("420.00"), DECEMBER,
                PaidBy.OWNER, false, null));

        assertThat(expenses.uncountedFor(propertyId))
                .singleElement()
                .satisfies(e -> {
                    assertThat(e.paidBy()).isEqualTo(PaidBy.OWNER);
                    assertThat(e.reducesOwnerNet())
                            .as("the owner does not reimburse themselves")
                            .isFalse();
                });

        assertThat(expenses.reimbursableTotal(propertyId, Currency.MAD).isZero()).isTrue();
        assertThat(expenses.ownerPaidTotal(propertyId, Currency.MAD))
                .isEqualTo(Money.ofDirhams("420.00"));
    }

    @Test
    @DisplayName("an owner-paid expense cannot be reimbursable")
    void ownerPaidCannotBeReimbursable() {
        assertThatThrownBy(() -> expenses.record(new NewExpense(
                propertyId, null, null,
                ExpenseCategory.UTILITIES, "Facture",
                Money.ofDirhams("420.00"), DECEMBER,
                PaidBy.OWNER, true, null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("does not reimburse themselves");
    }

    @Test
    @DisplayName("a large bill the owner paid needs no approval from them")
    void ownerPaidNeverNeedsApproval() {
        RecordedExpense recorded = expenses.record(new NewExpense(
                propertyId, null, null,
                ExpenseCategory.UTILITIES, "Grosse facture",
                Money.ofDirhams("5000.00"), DECEMBER,
                PaidBy.OWNER, false, null));

        assertThat(recorded.approvalStatus()).isEqualTo(ApprovalStatus.AUTO_APPROVED);
    }

    // ---- Double counting ----------------------------------------------------

    @Test
    @DisplayName("an expense already in a statement is never counted again")
    void countedExpensesDropOut() {
        RecordedExpense recorded = expenses.record(cleaning("300.00"));
        UUID statementId = UUID.randomUUID();

        expenses.attachToStatement(java.util.List.of(recorded.id()), statementId);

        assertThat(expenses.uncountedFor(propertyId))
                .as("counting it twice would charge the owner twice")
                .isEmpty();
    }

    @Test
    @DisplayName("a receipt handed in late lands in the next statement, not nowhere")
    void lateReceiptsAreNotLost() {
        // November's statement went out on 5 December.
        RecordedExpense november = expenses.record(new NewExpense(
                propertyId, null, cleanerId,
                ExpenseCategory.CLEANING, "Ménage 28 novembre",
                Money.ofDirhams("300.00"), LocalDate.of(2026, 11, 28),
                PaidBy.OPERATOR, true, null));
        expenses.attachToStatement(java.util.List.of(november.id()), UUID.randomUUID());

        // Fatima hands in a forgotten receipt from 30 November on 8 December.
        expenses.record(new NewExpense(
                propertyId, null, cleanerId,
                ExpenseCategory.CLEANING, "Ménage 30 novembre (oublié)",
                Money.ofDirhams("300.00"), LocalDate.of(2026, 11, 30),
                PaidBy.OPERATOR, true, null));

        // Filtering by date would drop it. Filtering by statementId carries it.
        assertThat(expenses.uncountedFor(propertyId))
                .singleElement()
                .satisfies(e -> assertThat(e.description()).contains("oublié"));
    }

    @Test
    void anExpenseCannotBeAttachedToTwoStatements() {
        RecordedExpense recorded = expenses.record(cleaning("300.00"));
        expenses.attachToStatement(java.util.List.of(recorded.id()), UUID.randomUUID());

        assertThatThrownBy(() -> expenses.attachToStatement(
                java.util.List.of(recorded.id()), UUID.randomUUID()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("already in statement");
    }

    // ---- Totals and per-stay cost -------------------------------------------

    @Test
    void sumsOnlyWhatReducesTheOwnersNet() {
        expenses.record(cleaning("300.00"));
        expenses.record(cleaning("300.00"));
        expenses.record(supplies("150.00"));
        expenses.record(waterHeater("3800.00"));        // PENDING — excluded
        expenses.record(new NewExpense(                 // owner-paid — excluded
                propertyId, null, null,
                ExpenseCategory.UTILITIES, "ONEE",
                Money.ofDirhams("420.00"), DECEMBER,
                PaidBy.OWNER, false, null));

        assertThat(expenses.reimbursableTotal(propertyId, Currency.MAD))
                .isEqualTo(Money.ofDirhams("750.00"));
    }

    @Test
    @DisplayName("expenses can be traced to one stay — the cost-per-stay figure")
    void expensesLinkToABooking() {
        UUID bookingId = insertBooking("2026-12-10", "2026-12-15");

        expenses.record(new NewExpense(
                propertyId, bookingId, cleanerId,
                ExpenseCategory.CLEANING, "Ménage après départ",
                Money.ofDirhams("300.00"), DECEMBER,
                PaidBy.OPERATOR, true, null));
        expenses.record(supplies("150.00"));   // not tied to a stay

        assertThat(expenses.forBooking(bookingId))
                .singleElement()
                .extracting(ExpenseSummary::amount)
                .satisfies(amount -> assertThat(amount).isEqualByComparingTo("300.00"));
    }

    // ---- Terms come from the contract in force ------------------------------

    @Test
    @DisplayName("an expense with no mandate covering its date is refused")
    void anExpenseNeedsAContract() {
        assertThatThrownBy(() -> expenses.record(new NewExpense(
                propertyId, null, null,
                ExpenseCategory.CLEANING, "Avant le mandat",
                Money.ofDirhams("300.00"), LocalDate.of(2025, 6, 1),
                PaidBy.OPERATOR, true, null)))
                .hasMessageContaining("No active contract");
    }

    @Test
    @DisplayName("the limit applied is the one in force when the money was spent")
    void theLimitIsHistorical() {
        // The mandate changes on 1 July: the limit rises from 500 to 2 000.
        new JdbcTemplate(dataSource).update(
                "UPDATE contract SET end_date = ?::date WHERE property_id = ?::uuid",
                "2026-06-30", propertyId.toString());
        contract("2026-07-01", null, "0.1800", "2000.00");

        RecordedExpense june = expenses.record(new NewExpense(
                propertyId, null, null,
                ExpenseCategory.MAINTENANCE, "Réparation juin",
                Money.ofDirhams("1500.00"), LocalDate.of(2026, 6, 15),
                PaidBy.OPERATOR, true, null));

        RecordedExpense august = expenses.record(new NewExpense(
                propertyId, null, null,
                ExpenseCategory.MAINTENANCE, "Réparation août",
                Money.ofDirhams("1500.00"), LocalDate.of(2026, 8, 15),
                PaidBy.OPERATOR, true, null));

        assertThat(june.approvalStatus())
                .as("1 500 DH was over June's 500 DH limit")
                .isEqualTo(ApprovalStatus.PENDING);
        assertThat(august.approvalStatus())
                .as("the same amount is under August's 2 000 DH limit")
                .isEqualTo(ApprovalStatus.AUTO_APPROVED);
    }

    // ---- helpers -------------------------------------------------------------

    private NewExpense cleaning(String amount) {
        return new NewExpense(
                propertyId, null, cleanerId,
                ExpenseCategory.CLEANING, "Ménage après départ",
                Money.ofDirhams(amount), DECEMBER,
                PaidBy.OPERATOR, true, "https://example/receipt.jpg");
    }

    private NewExpense supplies(String amount) {
        return new NewExpense(
                propertyId, null, null,
                ExpenseCategory.SUPPLIES, "Consommables",
                Money.ofDirhams(amount), DECEMBER,
                PaidBy.OPERATOR, true, null);
    }

    private NewExpense waterHeater(String amount) {
        return new NewExpense(
                propertyId, null, null,
                ExpenseCategory.MAINTENANCE, "Remplacement chauffe-eau",
                Money.ofDirhams(amount), DECEMBER,
                PaidBy.OPERATOR, true, null);
    }

    private void contract(String start, String end, String rate, String limit) {
        new JdbcTemplate(dataSource).update("""
                INSERT INTO contract (
                    id, property_id, owner_id, start_date, end_date,
                    commission_rate, commission_basis, settlement_model,
                    auto_approve_limit, status
                )
                SELECT gen_random_uuid(), p.id, p.owner_id, ?::date, ?::date,
                       ?::numeric, 'GROSS', 'OWNER_COLLECTS', ?::numeric, 'ACTIVE'
                FROM property p WHERE p.id = ?::uuid
                """, start, end, rate, limit, propertyId.toString());
    }

    private UUID insertBooking(String checkIn, String checkOut) {
        UUID id = UUID.randomUUID();
        new JdbcTemplate(dataSource).update("""
                INSERT INTO booking (
                    id, property_id, check_in, check_out, guest_name, guest_count,
                    gross_amount, platform_fee, cleaning_fee, source, status
                ) VALUES (
                    ?::uuid, ?::uuid, ?::date, ?::date, 'Marie Dupont', 2,
                    3500.00, 105.00, 0, 'AIRBNB', 'COMPLETED'
                )
                """, id.toString(), propertyId.toString(), checkIn, checkOut);
        return id;
    }
}
