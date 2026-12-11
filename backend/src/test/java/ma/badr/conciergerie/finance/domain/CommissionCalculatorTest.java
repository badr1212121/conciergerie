package ma.badr.conciergerie.finance.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;
import ma.badr.conciergerie.contract.api.CommissionBasis;
import ma.badr.conciergerie.finance.domain.CommissionCalculator.Input;
import ma.badr.conciergerie.finance.domain.CommissionCalculator.Result;
import ma.badr.conciergerie.shared.Money;
import ma.badr.conciergerie.shared.Money.Currency;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CommissionCalculatorTest {

    private final CommissionCalculator calculator = new CommissionCalculator();

    private static Money dh(String amount) {
        return Money.ofDirhams(amount);
    }

    private static BigDecimal rate(String value) {
        return new BigDecimal(value);
    }

    /** The November example from SYSTEM-DESIGN.md §4.11. */
    @Test
    @DisplayName("the November statement: 11 200 gross, 18%, 1 050 advanced")
    void theWorkedExample() {
        Input input = new Input(
                List.of(dh("3200.00"), dh("2400.00"), dh("5600.00")),
                List.of(dh("96.00"), dh("72.00"), dh("168.00")),
                List.of(Money.zero(Currency.MAD)),
                dh("1050.00"),
                dh("420.00"),
                rate("0.18"),
                CommissionBasis.GROSS,
                true,
                Currency.MAD);

        Result result = calculator.calculate(input);

        assertThat(result.grossRevenue()).isEqualTo(dh("11200.00"));
        assertThat(result.platformFees()).isEqualTo(dh("336.00"));
        assertThat(result.commissionBase()).isEqualTo(dh("11200.00"));
        assertThat(result.commission()).isEqualTo(dh("2016.00"));
        assertThat(result.netToOwner()).isEqualTo(dh("8134.00"));
    }

    @Test
    @DisplayName("owner-paid expenses are shown but never deducted")
    void ownerPaidExpensesDoNotReduceTheNet() {
        Result withoutOwnerPaid = calculator.calculate(input(
                dh("10000.00"), dh("0.00"), dh("0.00"), dh("0.00"),
                rate("0.18"), CommissionBasis.GROSS, true));

        Result withOwnerPaid = calculator.calculate(input(
                dh("10000.00"), dh("0.00"), dh("0.00"), dh("5000.00"),
                rate("0.18"), CommissionBasis.GROSS, true));

        assertThat(withOwnerPaid.netToOwner()).isEqualTo(withoutOwnerPaid.netToOwner());
        assertThat(withOwnerPaid.ownerPaidExpenses()).isEqualTo(dh("5000.00"));
    }

    /**
     * The warning from Guide Conciergerie p.11 — the difference the contract
     * must settle before any code is written.
     */
    @Test
    @DisplayName("gross versus net of platform fee is worth 61 DH a month here")
    void theBasisChangesTheCommission() {
        Money gross = dh("11200.00");
        Money fees = dh("336.00");

        Result onGross = calculator.calculate(input(
                gross, fees, dh("0.00"), dh("0.00"),
                rate("0.18"), CommissionBasis.GROSS, true));

        Result onNet = calculator.calculate(input(
                gross, fees, dh("0.00"), dh("0.00"),
                rate("0.18"), CommissionBasis.NET_OF_PLATFORM_FEE, true));

        assertThat(onGross.commission()).isEqualTo(dh("2016.00"));
        assertThat(onNet.commission()).isEqualTo(dh("1955.52"));
        assertThat(onGross.commission().minus(onNet.commission()))
                .isEqualTo(dh("60.48"));
    }

    @Test
    @DisplayName("a non-commissionable cleaning fee leaves the base")
    void cleaningFeeCanBeExcludedFromTheBase() {
        Input input = new Input(
                List.of(dh("5000.00")),
                List.of(dh("0.00")),
                List.of(dh("300.00")),
                Money.zero(Currency.MAD),
                Money.zero(Currency.MAD),
                rate("0.18"),
                CommissionBasis.GROSS,
                false,
                Currency.MAD);

        Result result = calculator.calculate(input);

        assertThat(result.commissionBase()).isEqualTo(dh("4700.00"));
        assertThat(result.commission()).isEqualTo(dh("846.00"));
    }

    @Test
    @DisplayName("commission plus net equals gross, less reimbursements")
    void theStatementArithmeticHolds() {
        Result result = calculator.calculate(input(
                dh("11200.00"), dh("336.00"), dh("1050.00"), dh("0.00"),
                rate("0.18"), CommissionBasis.GROSS, true));

        Money recomposed = result.commission()
                .plus(result.netToOwner())
                .plus(result.reimbursedExpenses());

        assertThat(recomposed).isEqualTo(result.grossRevenue());
    }

    @Test
    void anEmptyMonthProducesZeros() {
        Input input = new Input(
                List.of(), List.of(), List.of(),
                Money.zero(Currency.MAD), Money.zero(Currency.MAD),
                rate("0.18"), CommissionBasis.GROSS, true, Currency.MAD);

        Result result = calculator.calculate(input);

        assertThat(result.grossRevenue().isZero()).isTrue();
        assertThat(result.commission().isZero()).isTrue();
        assertThat(result.netToOwner().isZero()).isTrue();
    }

    @Test
    @DisplayName("expenses may exceed revenue — the owner then owes money")
    void aLossMonthIsRepresentable() {
        Result result = calculator.calculate(input(
                dh("1000.00"), dh("0.00"), dh("3000.00"), dh("0.00"),
                rate("0.18"), CommissionBasis.GROSS, true));

        assertThat(result.netToOwner().isNegative()).isTrue();
        assertThat(result.netToOwner()).isEqualTo(dh("-2180.00"));
    }

    @Test
    void zeroCommissionIsValid() {
        Result result = calculator.calculate(input(
                dh("10000.00"), dh("0.00"), dh("0.00"), dh("0.00"),
                rate("0.00"), CommissionBasis.GROSS, true));

        assertThat(result.commission().isZero()).isTrue();
        assertThat(result.netToOwner()).isEqualTo(dh("10000.00"));
    }

    @Test
    void roundsHalfUpOnAwkwardAmounts() {
        Result result = calculator.calculate(input(
                dh("8333.00"), dh("0.00"), dh("0.00"), dh("0.00"),
                rate("0.18"), CommissionBasis.GROSS, true));

        assertThat(result.commission()).isEqualTo(dh("1499.94"));
    }

    @Test
    @DisplayName("the explanation names the rate and the base")
    void explanationIsHumanReadable() {
        Result result = calculator.calculate(input(
                dh("11200.00"), dh("336.00"), dh("0.00"), dh("0.00"),
                rate("0.18"), CommissionBasis.NET_OF_PLATFORM_FEE, true));

        assertThat(result.explanation())
                .contains("18")
                .contains("net des frais de plateforme")
                .contains("10864.00");
    }

    @Test
    void rejectsARateAboveOneHundredPercent() {
        assertThatThrownBy(() -> input(
                dh("1000.00"), dh("0.00"), dh("0.00"), dh("0.00"),
                rate("1.50"), CommissionBasis.GROSS, true))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("between 0 and 1");
    }

    @Test
    void rejectsANegativeRate() {
        assertThatThrownBy(() -> input(
                dh("1000.00"), dh("0.00"), dh("0.00"), dh("0.00"),
                rate("-0.10"), CommissionBasis.GROSS, true))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsNegativeExpenses() {
        assertThatThrownBy(() -> input(
                dh("1000.00"), dh("0.00"), dh("-50.00"), dh("0.00"),
                rate("0.18"), CommissionBasis.GROSS, true))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("negative");
    }

    private static Input input(Money gross, Money platformFee, Money reimbursed,
                               Money ownerPaid, BigDecimal commissionRate,
                               CommissionBasis basis, boolean cleaningCommissionable) {
        return new Input(
                List.of(gross),
                List.of(platformFee),
                List.of(Money.zero(Currency.MAD)),
                reimbursed,
                ownerPaid,
                commissionRate,
                basis,
                cleaningCommissionable,
                Currency.MAD);
    }
}
