package ma.badr.conciergerie.finance.internal;

import java.time.LocalDate;
import java.util.UUID;

/**
 * An expense cannot be recorded against a property with no mandate on that
 * date: there would be no approval limit to apply, and nobody to charge.
 */
public class NoContractForExpenseException extends RuntimeException {
    public NoContractForExpenseException(UUID propertyId, LocalDate on) {
        super("No active contract for property %s on %s, so the expense has no terms"
                .formatted(propertyId, on));
    }
}
