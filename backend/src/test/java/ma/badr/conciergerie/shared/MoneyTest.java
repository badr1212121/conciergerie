package ma.badr.conciergerie.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import ma.badr.conciergerie.shared.Money.Currency;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MoneyTest {

    @Test
    @DisplayName("18% of 12 000 DH is exactly 2 160 DH")
    void commissionIsExact() {
        Money gross = Money.ofDirhams("12000.00");

        Money commission = gross.times(new BigDecimal("0.18"));

        assertThat(commission).isEqualTo(Money.ofDirhams("2160.00"));
        assertThat(commission.toDecimal()).isEqualByComparingTo("2160.00");
    }

    @Test
    @DisplayName("no drift when summing many amounts")
    void noAccumulatedDrift() {
        // The same sum in double arithmetic produces 8639.999999999998
        Money total = Money.zero(Currency.MAD);
        for (int i = 0; i < 4; i++) {
            total = total.plus(Money.ofDirhams("12000.00").times(new BigDecimal("0.18")));
        }

        assertThat(total).isEqualTo(Money.ofDirhams("8640.00"));
    }

    @Test
    void addsAndSubtracts() {
        Money gross = Money.ofDirhams("11200.00");
        Money commission = Money.ofDirhams("2016.00");
        Money expenses = Money.ofDirhams("1050.00");

        Money net = gross.minus(commission).minus(expenses);

        assertThat(net).isEqualTo(Money.ofDirhams("8134.00"));
    }

    @Test
    @DisplayName("statement arithmetic holds: commission + net == gross")
    void partsSumToWhole() {
        Money gross = Money.ofDirhams("11200.00");
        Money commission = gross.times(new BigDecimal("0.18"));

        Money net = gross.minus(commission);

        assertThat(commission.plus(net)).isEqualTo(gross);
    }

    @Test
    void roundsHalfUp() {
        Money gross = Money.ofDirhams("8333.00");

        Money commission = gross.times(new BigDecimal("0.18"));

        // 8333.00 * 0.18 = 1499.94
        assertThat(commission).isEqualTo(Money.ofDirhams("1499.94"));
    }

    @Test
    void comparesAmounts() {
        Money limit = Money.ofDirhams("500.00");

        assertThat(Money.ofDirhams("3800.00").isGreaterThan(limit)).isTrue();
        assertThat(Money.ofDirhams("300.00").isGreaterThan(limit)).isFalse();
        assertThat(Money.ofDirhams("500.00").isGreaterThan(limit)).isFalse();
    }

    @Test
    @DisplayName("zero and 0.00 are the same value")
    void zeroEquality() {
        assertThat(Money.zero(Currency.MAD)).isEqualTo(Money.ofDirhams("0.00"));
    }

    @Test
    void rendersWithCurrency() {
        assertThat(Money.ofDirhams("2016.00")).hasToString("2016.00 MAD");
    }

    @Test
    void requiresACurrency() {
        // An amount without a currency is meaningless.
        assertThatThrownBy(() -> new Money(100L, null))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("currency");
    }
}
