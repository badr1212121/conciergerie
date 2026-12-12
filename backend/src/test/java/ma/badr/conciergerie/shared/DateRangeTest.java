package ma.badr.conciergerie.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class DateRangeTest {

    private static DateRange range(int startDay, int endDay) {
        return DateRange.of(
                LocalDate.of(2026, 12, startDay),
                LocalDate.of(2026, 12, endDay));
    }

    @Test
    @DisplayName("10 to 15 is five nights, not four or six")
    void countsNights() {
        assertThat(range(10, 15).nights()).isEqualTo(5);
    }

    @Test
    void rejectsEndBeforeStart() {
        assertThatThrownBy(() -> range(15, 10))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("a zero-night stay is not a stay")
    void rejectsSameDay() {
        assertThatThrownBy(() -> range(10, 10))
                .isInstanceOf(IllegalArgumentException.class);
    }

    /**
     * The six cases around an existing booking of [10, 15). Getting any of
     * these wrong either loses revenue or puts two guests in one apartment.
     */
    @Nested
    class Overlap {

        private final DateRange existing = range(10, 15);

        @Test
        @DisplayName("ends before it starts: free")
        void before() {
            assertThat(existing.overlaps(range(5, 8))).isFalse();
        }

        @Test
        @DisplayName("ends exactly on check-in day: free")
        void endsOnCheckInDay() {
            assertThat(existing.overlaps(range(5, 10))).isFalse();
        }

        @Test
        @DisplayName("straddles the start: conflict")
        void straddlesStart() {
            assertThat(existing.overlaps(range(8, 12))).isTrue();
        }

        @Test
        @DisplayName("entirely inside: conflict")
        void inside() {
            assertThat(existing.overlaps(range(11, 13))).isTrue();
        }

        @Test
        @DisplayName("straddles the end: conflict")
        void straddlesEnd() {
            assertThat(existing.overlaps(range(12, 18))).isTrue();
        }

        @Test
        @DisplayName("starts on checkout day: free — one leaves at 11:00, one arrives at 15:00")
        void startsOnCheckOutDay() {
            assertThat(existing.overlaps(range(15, 20))).isFalse();
        }

        @Test
        @DisplayName("starts after it ends: free")
        void after() {
            assertThat(existing.overlaps(range(20, 25))).isFalse();
        }

        @Test
        @DisplayName("covers it entirely: conflict")
        void covers() {
            assertThat(existing.overlaps(range(5, 20))).isTrue();
        }

        @Test
        void isSymmetric() {
            DateRange other = range(12, 18);

            assertThat(existing.overlaps(other)).isEqualTo(other.overlaps(existing));
        }
    }

    @Nested
    class Contains {

        private final DateRange stay = range(10, 15);

        @Test
        void includesTheStartDay() {
            assertThat(stay.contains(LocalDate.of(2026, 12, 10))).isTrue();
        }

        @Test
        void includesTheLastNight() {
            assertThat(stay.contains(LocalDate.of(2026, 12, 14))).isTrue();
        }

        @Test
        @DisplayName("excludes the checkout day — it belongs to the next guest")
        void excludesTheEndDay() {
            assertThat(stay.contains(LocalDate.of(2026, 12, 15))).isFalse();
        }
    }

    @Test
    void rendersAsHalfOpen() {
        assertThat(range(10, 15)).hasToString("[2026-12-10, 2026-12-15)");
    }
}
