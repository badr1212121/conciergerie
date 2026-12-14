package ma.badr.conciergerie.finance.domain;

import java.math.BigDecimal;
import java.util.List;
import ma.badr.conciergerie.contract.api.CommissionBasis;
import ma.badr.conciergerie.shared.Money;

/**
 * The money engine.
 *
 * <p>Pure functions: no database, no Spring, no I/O. That is what lets the
 * whole thing be exercised in milliseconds and checked against hundreds of
 * random inputs, which matters more here than anywhere else in the system —
 * a booking error costs an apology, a money error costs the owner.
 *
 * <p>The policy questions it encodes (gross or net of platform fee, is the
 * cleaning fee commissionable) are commercial decisions that belong in the
 * signed contract. This class applies them; it does not choose them.
 */
public final class CommissionCalculator {

    /** The commercial convention. Chosen once, documented, never changed. */
    public static final java.math.RoundingMode ROUNDING = java.math.RoundingMode.HALF_UP;

    public Result calculate(Input input) {
        Money.Currency currency = input.currency();

        Money gross = sum(input.grossAmounts(), currency);
        Money platformFees = sum(input.platformFees(), currency);
        Money cleaningFees = sum(input.cleaningFees(), currency);

        Money base = switch (input.basis()) {
            case GROSS -> gross;
            case NET_OF_PLATFORM_FEE -> gross.minus(platformFees);
        };

        // Some owners agree the cleaning fee is passed straight through and
        // is not part of what the operator earns a percentage on.
        if (!input.cleaningFeeIsCommissionable()) {
            base = base.minus(cleaningFees);
        }

        Money commission = base.times(input.commissionRate());

        // Commission is taken on what was earned, and reimbursements are
        // recovered from the owner's share. Expenses the owner paid directly
        // are shown for information and never deducted.
        Money net = gross.minus(commission).minus(input.reimbursedExpenses());

        return new Result(
                gross,
                platformFees,
                base,
                commission,
                input.reimbursedExpenses(),
                input.ownerPaidExpenses(),
                net,
                explain(input, base));
    }

    private static Money sum(List<Money> amounts, Money.Currency currency) {
        Money total = Money.zero(currency);
        for (Money amount : amounts) {
            total = total.plus(amount);
        }
        return total;
    }

    /**
     * A sentence the owner can read when they ask where a number came from.
     * Rare in systems like this, and disproportionately good for trust.
     */
    private static String explain(Input input, Money base) {
        String percent = input.commissionRate()
                .multiply(BigDecimal.valueOf(100))
                .stripTrailingZeros()
                .toPlainString();
        String basis = input.basis() == CommissionBasis.GROSS
                ? "du montant brut"
                : "du montant net des frais de plateforme";
        String cleaning = input.cleaningFeeIsCommissionable()
                ? ""
                : ", hors frais de ménage";
        return "%s %% %s%s, soit %s".formatted(percent, basis, cleaning, base);
    }

    /**
     * Everything the calculation needs, and nothing it does not. Taking the
     * amounts as lists rather than a pre-computed total keeps the summation
     * inside the tested code.
     */
    public record Input(
            List<Money> grossAmounts,
            List<Money> platformFees,
            List<Money> cleaningFees,
            Money reimbursedExpenses,
            Money ownerPaidExpenses,
            BigDecimal commissionRate,
            CommissionBasis basis,
            boolean cleaningFeeIsCommissionable,
            Money.Currency currency) {

        public Input {
            if (commissionRate.signum() < 0 || commissionRate.compareTo(BigDecimal.ONE) > 0) {
                throw new IllegalArgumentException(
                        "commission rate must be between 0 and 1, was " + commissionRate);
            }
            if (reimbursedExpenses.isNegative() || ownerPaidExpenses.isNegative()) {
                throw new IllegalArgumentException("expenses cannot be negative");
            }
        }
    }

    public record Result(
            Money grossRevenue,
            Money platformFees,
            Money commissionBase,
            Money commission,
            Money reimbursedExpenses,
            Money ownerPaidExpenses,
            Money netToOwner,
            String explanation) {
    }
}
