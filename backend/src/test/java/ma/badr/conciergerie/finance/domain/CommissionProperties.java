package ma.badr.conciergerie.finance.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import ma.badr.conciergerie.contract.api.CommissionBasis;
import ma.badr.conciergerie.finance.domain.CommissionCalculator.Input;
import ma.badr.conciergerie.finance.domain.CommissionCalculator.Result;
import ma.badr.conciergerie.shared.Money;
import ma.badr.conciergerie.shared.Money.Currency;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.LongRange;

/**
 * Invariants that must hold for every input, not just the examples we thought
 * of. jqwik generates hundreds of cases per property and shrinks any failure
 * to the smallest input that still breaks it.
 *
 * <p>Worth the effort here specifically: these are the calculations an owner
 * checks with a calculator.
 */
class CommissionProperties {

    private final CommissionCalculator calculator = new CommissionCalculator();

    @Property
    void commissionIsNeverNegative(
            @ForAll @LongRange(min = 0, max = 100_000_00) long grossCentimes,
            @ForAll @IntRange(min = 0, max = 10_000) int rateBasisPoints) {

        Result result = calculator.calculate(input(grossCentimes, 0, 0, 0, rateBasisPoints));

        assertThat(result.commission().isNegative()).isFalse();
    }

    @Property
    void commissionNeverExceedsTheBase(
            @ForAll @LongRange(min = 0, max = 100_000_00) long grossCentimes,
            @ForAll @IntRange(min = 0, max = 10_000) int rateBasisPoints) {

        Result result = calculator.calculate(input(grossCentimes, 0, 0, 0, rateBasisPoints));

        assertThat(result.commission().centimes())
                .isLessThanOrEqualTo(result.commissionBase().centimes());
    }

    /**
     * The one that matters most: every centime is accounted for. A rounding
     * remainder must land somewhere, never vanish.
     */
    @Property
    void nothingIsLostInTheSplit(
            @ForAll @LongRange(min = 0, max = 100_000_00) long grossCentimes,
            @ForAll @LongRange(min = 0, max = 50_000_00) long expenseCentimes,
            @ForAll @IntRange(min = 0, max = 10_000) int rateBasisPoints) {

        Result result = calculator.calculate(
                input(grossCentimes, 0, expenseCentimes, 0, rateBasisPoints));

        Money recomposed = result.commission()
                .plus(result.netToOwner())
                .plus(result.reimbursedExpenses());

        assertThat(recomposed).isEqualTo(result.grossRevenue());
    }

    @Property
    void ownerPaidExpensesNeverAffectTheNet(
            @ForAll @LongRange(min = 0, max = 100_000_00) long grossCentimes,
            @ForAll @LongRange(min = 0, max = 50_000_00) long ownerPaidCentimes,
            @ForAll @IntRange(min = 0, max = 10_000) int rateBasisPoints) {

        Result withNone = calculator.calculate(
                input(grossCentimes, 0, 0, 0, rateBasisPoints));
        Result withSome = calculator.calculate(
                input(grossCentimes, 0, 0, ownerPaidCentimes, rateBasisPoints));

        assertThat(withSome.netToOwner()).isEqualTo(withNone.netToOwner());
    }

    @Property
    void netOfPlatformFeeNeverYieldsMoreThanGross(
            @ForAll @LongRange(min = 100, max = 100_000_00) long grossCentimes,
            @ForAll @IntRange(min = 0, max = 10_000) int rateBasisPoints) {

        long feeCentimes = grossCentimes / 10;

        Result onGross = calculator.calculate(
                input(grossCentimes, feeCentimes, 0, 0, rateBasisPoints, CommissionBasis.GROSS));
        Result onNet = calculator.calculate(
                input(grossCentimes, feeCentimes, 0, 0, rateBasisPoints,
                        CommissionBasis.NET_OF_PLATFORM_FEE));

        assertThat(onNet.commission().centimes())
                .isLessThanOrEqualTo(onGross.commission().centimes());
    }

    @Property
    void aZeroRateLeavesEverythingWithTheOwner(
            @ForAll @LongRange(min = 0, max = 100_000_00) long grossCentimes) {

        Result result = calculator.calculate(input(grossCentimes, 0, 0, 0, 0));

        assertThat(result.commission().isZero()).isTrue();
        assertThat(result.netToOwner()).isEqualTo(result.grossRevenue());
    }

    private Input input(long grossCentimes, long feeCentimes, long reimbursedCentimes,
                        long ownerPaidCentimes, int rateBasisPoints) {
        return input(grossCentimes, feeCentimes, reimbursedCentimes, ownerPaidCentimes,
                rateBasisPoints, CommissionBasis.GROSS);
    }

    private Input input(long grossCentimes, long feeCentimes, long reimbursedCentimes,
                        long ownerPaidCentimes, int rateBasisPoints,
                        CommissionBasis basis) {
        BigDecimal rate = BigDecimal.valueOf(rateBasisPoints)
                .divide(BigDecimal.valueOf(10_000), 4, RoundingMode.UNNECESSARY);
        return new Input(
                List.of(new Money(grossCentimes, Currency.MAD)),
                List.of(new Money(feeCentimes, Currency.MAD)),
                List.of(Money.zero(Currency.MAD)),
                new Money(reimbursedCentimes, Currency.MAD),
                new Money(ownerPaidCentimes, Currency.MAD),
                rate,
                basis,
                true,
                Currency.MAD);
    }
}
