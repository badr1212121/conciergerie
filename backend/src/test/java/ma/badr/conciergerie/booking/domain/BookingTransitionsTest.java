package ma.badr.conciergerie.booking.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ma.badr.conciergerie.booking.api.BookingStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class BookingTransitionsTest {

    @Test
    void confirmedGuestCanArrive() {
        assertThat(BookingTransitions.isAllowed(
                BookingStatus.CONFIRMED, BookingStatus.IN_PROGRESS)).isTrue();
    }

    @Test
    void arrivedGuestCanLeave() {
        assertThat(BookingTransitions.isAllowed(
                BookingStatus.IN_PROGRESS, BookingStatus.COMPLETED)).isTrue();
    }

    @Test
    void confirmedBookingCanBeCancelled() {
        assertThat(BookingTransitions.isAllowed(
                BookingStatus.CONFIRMED, BookingStatus.CANCELLED)).isTrue();
    }

    @Test
    void confirmedBookingCanBecomeANoShow() {
        assertThat(BookingTransitions.isAllowed(
                BookingStatus.CONFIRMED, BookingStatus.NO_SHOW)).isTrue();
    }

    @Test
    @DisplayName("a stay in progress cannot be cancelled — the guest is inside")
    void cannotCancelAStayInProgress() {
        assertThat(BookingTransitions.isAllowed(
                BookingStatus.IN_PROGRESS, BookingStatus.CANCELLED)).isFalse();
    }

    @Test
    @DisplayName("a completed stay cannot be undone")
    void completedIsTerminal() {
        assertThat(BookingTransitions.allowedFrom(BookingStatus.COMPLETED)).isEmpty();
    }

    @Test
    @DisplayName("a cancelled booking is never resurrected — the dates may be resold")
    void cancelledIsTerminal() {
        assertThat(BookingTransitions.allowedFrom(BookingStatus.CANCELLED)).isEmpty();
    }

    @Test
    void noShowIsTerminal() {
        assertThat(BookingTransitions.allowedFrom(BookingStatus.NO_SHOW)).isEmpty();
    }

    @Test
    void skippingArrivalIsRejected() {
        assertThat(BookingTransitions.isAllowed(
                BookingStatus.CONFIRMED, BookingStatus.COMPLETED)).isFalse();
    }

    @Test
    void requireThrowsOnAnIllegalMove() {
        assertThatThrownBy(() -> BookingTransitions.require(
                BookingStatus.COMPLETED, BookingStatus.CANCELLED))
                .isInstanceOf(BookingTransitions.IllegalBookingTransitionException.class)
                .hasMessageContaining("COMPLETED")
                .hasMessageContaining("CANCELLED");
    }

    @ParameterizedTest
    @EnumSource(BookingStatus.class)
    @DisplayName("no status can transition to itself")
    void noSelfTransitions(BookingStatus status) {
        assertThat(BookingTransitions.isAllowed(status, status)).isFalse();
    }

    @ParameterizedTest
    @EnumSource(value = BookingStatus.class, names = {"COMPLETED", "CANCELLED", "NO_SHOW"})
    @DisplayName("terminal statuses report themselves as terminal")
    void terminalStatusesAgreeWithTheMachine(BookingStatus status) {
        assertThat(status.isTerminal()).isTrue();
        assertThat(BookingTransitions.allowedFrom(status)).isEmpty();
    }

    @Test
    @DisplayName("exactly the two active statuses block dates")
    void onlyActiveStatusesBlockDates() {
        assertThat(BookingStatus.CONFIRMED.blocksDates()).isTrue();
        assertThat(BookingStatus.IN_PROGRESS.blocksDates()).isTrue();

        assertThat(BookingStatus.COMPLETED.blocksDates()).isFalse();
        assertThat(BookingStatus.CANCELLED.blocksDates()).isFalse();
        assertThat(BookingStatus.NO_SHOW.blocksDates()).isFalse();
    }
}
