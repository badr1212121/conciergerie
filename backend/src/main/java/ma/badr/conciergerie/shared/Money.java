package ma.badr.conciergerie.shared;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * An amount of money, stored as minor units (centimes) so arithmetic is exact.
 *
 * <p>Never use double or float for money. {@code 12000.0 * 0.18} yields
 * 2160.0000000000005, and an owner who sees 8 639,99 DH where they expected
 * 8 640,00 does not think "floating point" — they think the operator cannot do
 * arithmetic.
 *
 * <p>An amount without a currency is meaningless, so the two always travel
 * together and mixing currencies throws rather than silently producing nonsense.
 */
public record Money(long centimes, Currency currency) implements Comparable<Money> {

    public Money {
        Objects.requireNonNull(currency, "currency is required");
    }

    public static Money zero(Currency currency) {
        return new Money(0L, currency);
    }

    public static Money ofDirhams(String amount) {
        return of(amount, Currency.MAD);
    }

    /**
     * Builds from a decimal string such as {@code "3500.00"}.
     * A String, never a double — a double has already lost precision before it
     * reaches this method.
     */
    public static Money of(String amount, Currency currency) {
        BigDecimal value = new BigDecimal(amount).setScale(2, RoundingMode.UNNECESSARY);
        return new Money(value.movePointRight(2).longValueExact(), currency);
    }

    public static Money of(BigDecimal amount, Currency currency) {
        BigDecimal scaled = amount.setScale(2, RoundingMode.HALF_UP);
        return new Money(scaled.movePointRight(2).longValueExact(), currency);
    }

    public Money plus(Money other) {
        requireSameCurrency(other);
        return new Money(Math.addExact(centimes, other.centimes), currency);
    }

    public Money minus(Money other) {
        requireSameCurrency(other);
        return new Money(Math.subtractExact(centimes, other.centimes), currency);
    }

    /**
     * Applies a rate such as 0.1800 (18%).
     *
     * <p>HALF_UP is the commercial convention. Whichever mode is chosen, it must
     * be documented and never changed — changing it silently alters past
     * calculations.
     */
    public Money times(BigDecimal rate) {
        BigDecimal result = BigDecimal.valueOf(centimes)
                .multiply(rate)
                .setScale(0, RoundingMode.HALF_UP);
        return new Money(result.longValueExact(), currency);
    }

    public boolean isGreaterThan(Money other) {
        requireSameCurrency(other);
        return centimes > other.centimes;
    }

    public boolean isNegative() {
        return centimes < 0;
    }

    public boolean isZero() {
        return centimes == 0;
    }

    /** The decimal representation, for persistence and display. */
    public BigDecimal toDecimal() {
        return BigDecimal.valueOf(centimes).movePointLeft(2);
    }

    @Override
    public int compareTo(Money other) {
        requireSameCurrency(other);
        return Long.compare(centimes, other.centimes);
    }

    @Override
    public String toString() {
        return toDecimal().toPlainString() + " " + currency;
    }

    private void requireSameCurrency(Money other) {
        if (currency != other.currency) {
            throw new CurrencyMismatchException(currency, other.currency);
        }
    }

    public enum Currency {
        MAD
    }

    public static class CurrencyMismatchException extends RuntimeException {
        public CurrencyMismatchException(Currency expected, Currency actual) {
            super("Cannot combine %s with %s".formatted(expected, actual));
        }
    }
}
